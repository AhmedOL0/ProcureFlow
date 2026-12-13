package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.procureflow.identity.api.AuthResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Purchase request lifecycle: idempotent creation (including a real
 * two-thread race on one key), draft editing rules, submit validation,
 * cancel transitions, supplier linkage and tenant isolation.
 */
class ProcurementIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgresContainer();

    @Test
    void createReplaysOnSameKey() {
        Fixture admin = provision(uniqueSlug("acme"));
        String key = "key-" + UUID.randomUUID();

        ResponseEntity<Map> first = create(admin.token(), key, Map.of("title", "Laptops"));
        assertEquals(HttpStatus.CREATED, first.getStatusCode());

        ResponseEntity<Map> replay = create(admin.token(), key, Map.of("title", "Laptops"));
        assertEquals(HttpStatus.OK, replay.getStatusCode());
        assertNotNull(first.getBody());
        assertNotNull(replay.getBody());
        assertEquals(first.getBody().get("id"), replay.getBody().get("id"));
        assertNotNull(replay.getHeaders().getFirst("X-Replay"));
    }

    @Test
    void missingIdempotencyKeyIsRejected() {
        Fixture admin = provision(uniqueSlug("acme"));

        ResponseEntity<String> response = rest.exchange(
                "/api/v1/purchase-requests",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("title", "Laptops"), bearer(admin.token())),
                String.class);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void idempotencyKeyIsValidated() {
        Fixture admin = provision(uniqueSlug("acme"));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                create(admin.token(), "   ", Map.of("title", "Blank key")).getStatusCode());
        assertEquals(
                HttpStatus.BAD_REQUEST,
                create(admin.token(), "k".repeat(101), Map.of("title", "Too long"))
                        .getStatusCode());
    }

    @Test
    void idempotencyIsScopedToTheRequester() {
        Fixture admin = provision(uniqueSlug("acme"));
        String first = member(admin, "one@" + admin.slug() + ".test").accessToken();
        String second = member(admin, "two@" + admin.slug() + ".test").accessToken();
        String key = "shared-" + UUID.randomUUID();

        ResponseEntity<Map> one = create(first, key, Map.of("title", "One laptops"));
        ResponseEntity<Map> two = create(second, key, Map.of("title", "Two laptops"));
        assertEquals(HttpStatus.CREATED, one.getStatusCode());
        assertEquals(HttpStatus.CREATED, two.getStatusCode());
        assertNotNull(one.getBody());
        assertNotNull(two.getBody());
        assertNotEquals(one.getBody().get("id"), two.getBody().get("id"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void draftsArePrivateToRequesterAndAdmins() {
        Fixture admin = provision(uniqueSlug("acme"));
        AuthResponse owner = member(admin, "owner@" + admin.slug() + ".test");
        AuthResponse other = member(admin, "other@" + admin.slug() + ".test");
        UUID draft = createId(owner.accessToken(), "Private draft", null);
        UUID submitted = createId(
                owner.accessToken(),
                "Shared request",
                List.of(Map.of("description", "Mouse", "quantity", 1, "unitPriceMinor", 2500)));
        assertEquals(
                HttpStatus.OK,
                post("/api/v1/purchase-requests/" + submitted + "/submit", owner.accessToken(), Map.of(), Map.class)
                        .getStatusCode());

        assertEquals(
                HttpStatus.OK,
                get("/api/v1/purchase-requests/" + draft, owner.accessToken(), Map.class)
                        .getStatusCode());
        assertEquals(
                HttpStatus.NOT_FOUND,
                get("/api/v1/purchase-requests/" + draft, other.accessToken(), String.class)
                        .getStatusCode());
        assertEquals(
                HttpStatus.OK,
                get("/api/v1/purchase-requests/" + submitted, other.accessToken(), Map.class)
                        .getStatusCode());

        ResponseEntity<Map> otherList = get("/api/v1/purchase-requests", other.accessToken(), Map.class);
        assertEquals(HttpStatus.OK, otherList.getStatusCode());
        assertNotNull(otherList.getBody());
        List<Map<String, Object>> rows =
                (List<Map<String, Object>>) otherList.getBody().get("content");
        assertEquals(1, rows.size());
        assertEquals(submitted.toString(), rows.get(0).get("id"));

        ResponseEntity<Map> adminList = get("/api/v1/purchase-requests", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, adminList.getStatusCode());
        assertNotNull(adminList.getBody());
        assertEquals(2, ((List<?>) adminList.getBody().get("content")).size());
    }

    @Test
    void concurrentCreatesWithSameKeyYieldOneRequest() throws Exception {
        Fixture admin = provision(uniqueSlug("acme"));
        String key = "race-" + UUID.randomUUID();
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<Map>> attempt = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return create(admin.token(), key, Map.of("title", "Race laptops"));
            };
            Future<ResponseEntity<Map>> first = pool.submit(attempt);
            Future<ResponseEntity<Map>> second = pool.submit(attempt);
            gate.countDown();

            var statusA = first.get(60, TimeUnit.SECONDS).getStatusCode();
            var statusB = second.get(60, TimeUnit.SECONDS).getStatusCode();
            assertTrue(statusA.is2xxSuccessful() && statusB.is2xxSuccessful());
            assertTrue((statusA == HttpStatus.CREATED && statusB == HttpStatus.OK)
                    || (statusA == HttpStatus.OK && statusB == HttpStatus.CREATED));

            ResponseEntity<Map> list = get("/api/v1/purchase-requests", admin.token(), Map.class);
            assertEquals(HttpStatus.OK, list.getStatusCode());
            assertNotNull(list.getBody());
            assertEquals(1, ((List<?>) list.getBody().get("content")).size());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void mineListsOnlyCallerRequests() {
        Fixture tenantA = provision(uniqueSlug("acme"));
        createId(tenantA.token(), "Laptops North", null);
        createId(tenantA.token(), "Laptops South", null);
        Fixture tenantB = provision(uniqueSlug("globex"));
        createId(tenantB.token(), "Other", null);

        ResponseEntity<Map> mine = get("/api/v1/purchase-requests/mine", tenantA.token(), Map.class);
        assertEquals(HttpStatus.OK, mine.getStatusCode());
        assertNotNull(mine.getBody());
        assertEquals(2, ((List<?>) mine.getBody().get("content")).size());
        assertEquals(2L, ((Number) mine.getBody().get("totalElements")).longValue());

        ResponseEntity<Map> foreign = get("/api/v1/purchase-requests/mine", tenantB.token(), Map.class);
        assertEquals(HttpStatus.OK, foreign.getStatusCode());
        assertEquals(1, ((List<?>) foreign.getBody().get("content")).size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void requestsPaginateAndSearchByTitle() {
        Fixture admin = provision(uniqueSlug("acme"));
        createId(admin.token(), "Laptops North", null);
        createId(admin.token(), "Laptops South", null);
        createId(admin.token(), "Monitors East", null);

        ResponseEntity<Map> page0 = get("/api/v1/purchase-requests?q=Laptops&size=1", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, page0.getStatusCode());
        assertNotNull(page0.getBody());
        assertEquals(1, ((List<?>) page0.getBody().get("content")).size());
        assertEquals(2L, ((Number) page0.getBody().get("totalElements")).longValue());
        assertEquals(2L, ((Number) page0.getBody().get("totalPages")).longValue());

        ResponseEntity<Map> page1 = get("/api/v1/purchase-requests?q=Laptops&size=1&page=1", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, page1.getStatusCode());
        List<Map<String, Object>> rows0 =
                (List<Map<String, Object>>) page0.getBody().get("content");
        List<Map<String, Object>> rows1 =
                (List<Map<String, Object>>) page1.getBody().get("content");
        assertEquals(1, rows1.size());
        assertNotEquals(rows0.get(0).get("id"), rows1.get(0).get("id"));

        ResponseEntity<Map> monitors = get("/api/v1/purchase-requests?q=monitors", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, monitors.getStatusCode());
        assertEquals(1, ((List<?>) monitors.getBody().get("content")).size());
    }

    @Test
    void fullDraftLifecycle() {
        Fixture admin = provision(uniqueSlug("acme"));

        UUID id = createId(admin.token(), "Laptops", null);

        ResponseEntity<String> emptySubmit =
                post("/api/v1/purchase-requests/" + id + "/submit", admin.token(), Map.of(), String.class);
        assertEquals(HttpStatus.BAD_REQUEST, emptySubmit.getStatusCode());

        ResponseEntity<Map> item = post(
                "/api/v1/purchase-requests/" + id + "/items",
                admin.token(),
                Map.of("description", "ThinkPad", "quantity", 20, "unitPriceMinor", 89900L),
                Map.class);
        assertEquals(HttpStatus.CREATED, item.getStatusCode());

        ResponseEntity<Map> submitted =
                post("/api/v1/purchase-requests/" + id + "/submit", admin.token(), Map.of(), Map.class);
        assertEquals(HttpStatus.OK, submitted.getStatusCode());
        assertNotNull(submitted.getBody());
        assertEquals("SUBMITTED", submitted.getBody().get("status"));
        assertEquals(1798000L, ((Number) submitted.getBody().get("totalMinor")).longValue());
        assertEquals("MAD", submitted.getBody().get("currency"));

        ResponseEntity<String> editAfterSubmit = rest.exchange(
                "/api/v1/purchase-requests/" + id,
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("title", "Changed"), bearer(admin.token())),
                String.class);
        assertEquals(HttpStatus.CONFLICT, editAfterSubmit.getStatusCode());

        ResponseEntity<Map> cancelled =
                post("/api/v1/purchase-requests/" + id + "/cancel", admin.token(), Map.of(), Map.class);
        assertEquals(HttpStatus.OK, cancelled.getStatusCode());
        assertNotNull(cancelled.getBody());
        assertEquals("CANCELLED", cancelled.getBody().get("status"));
    }

    @Test
    void itemsAreEditableOnlyInDraft() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID id = createId(
                admin.token(),
                "Laptops",
                List.of(Map.of("description", "Mouse", "quantity", 5, "unitPriceMinor", 2500)));

        ResponseEntity<Map> fetched = get("/api/v1/purchase-requests/" + id, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, fetched.getStatusCode());
        assertNotNull(fetched.getBody());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemList =
                (List<Map<String, Object>>) fetched.getBody().get("items");
        assertNotNull(itemList);
        assertEquals(1, itemList.size());
        UUID itemId = UUID.fromString(itemList.get(0).get("id").toString());

        ResponseEntity<Map> updated = rest.exchange(
                "/api/v1/purchase-request-items/" + itemId,
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("quantity", 10), bearer(admin.token())),
                Map.class);
        assertEquals(HttpStatus.OK, updated.getStatusCode());

        post("/api/v1/purchase-requests/" + id + "/submit", admin.token(), Map.of(), Map.class);

        ResponseEntity<String> frozen = rest.exchange(
                "/api/v1/purchase-request-items/" + itemId,
                HttpMethod.DELETE,
                new HttpEntity<>(bearer(admin.token())),
                String.class);
        assertEquals(HttpStatus.CONFLICT, frozen.getStatusCode());
    }

    @Test
    void deletingADraftRemovesItsLines() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID id = createId(
                admin.token(),
                "Laptops",
                List.of(Map.of("description", "ThinkPad", "quantity", 2, "unitPriceMinor", 89900)));

        ResponseEntity<String> deleted = rest.exchange(
                "/api/v1/purchase-requests/" + id,
                HttpMethod.DELETE,
                new HttpEntity<>(bearer(admin.token())),
                String.class);
        assertEquals(HttpStatus.NO_CONTENT, deleted.getStatusCode());

        assertEquals(
                HttpStatus.NOT_FOUND,
                get("/api/v1/purchase-requests/" + id, admin.token(), String.class)
                        .getStatusCode());
    }

    @Test
    void mixedCurrencyLinesAreRejected() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID id = createId(
                admin.token(),
                "Laptops",
                List.of(Map.of("description", "ThinkPad", "quantity", 2, "unitPriceMinor", 89900, "currency", "MAD")));

        ResponseEntity<String> eur = post(
                "/api/v1/purchase-requests/" + id + "/items",
                admin.token(),
                Map.of("description", "Souris", "quantity", 5, "unitPriceMinor", 2500, "currency", "EUR"),
                String.class);
        assertEquals(HttpStatus.BAD_REQUEST, eur.getStatusCode());
        assertNotNull(eur.getBody());
        assertTrue(eur.getBody().contains("MIXED_CURRENCY"));

        ResponseEntity<Map> mad = post(
                "/api/v1/purchase-requests/" + id + "/items",
                admin.token(),
                Map.of("description", "Mouse", "quantity", 5, "unitPriceMinor", 2500, "currency", "MAD"),
                Map.class);
        assertEquals(HttpStatus.CREATED, mad.getStatusCode());

        ResponseEntity<Map> fetched = get("/api/v1/purchase-requests/" + id, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, fetched.getStatusCode());
        assertNotNull(fetched.getBody());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> itemList =
                (List<Map<String, Object>>) fetched.getBody().get("items");
        assertNotNull(itemList);
        assertEquals(2, itemList.size());
        UUID firstId = UUID.fromString(itemList.get(0).get("id").toString());

        ResponseEntity<String> reprice = rest.exchange(
                "/api/v1/purchase-request-items/" + firstId,
                HttpMethod.PATCH,
                new HttpEntity<>(Map.of("currency", "EUR"), bearer(admin.token())),
                String.class);
        assertEquals(HttpStatus.BAD_REQUEST, reprice.getStatusCode());
        assertNotNull(reprice.getBody());
        assertTrue(reprice.getBody().contains("MIXED_CURRENCY"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void lowercaseCurrencyNormalizesToUpper() {
        // Budgets coerce codes the same way: accept any case, store upper.
        Fixture admin = provision(uniqueSlug("acme"));
        UUID id = createId(
                admin.token(),
                "Laptops",
                List.of(Map.of("description", "ThinkPad", "quantity", 2, "unitPriceMinor", 89900, "currency", "mad")));

        ResponseEntity<Map> fetched = get("/api/v1/purchase-requests/" + id, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, fetched.getStatusCode());
        assertNotNull(fetched.getBody());
        List<Map<String, Object>> itemList =
                (List<Map<String, Object>>) fetched.getBody().get("items");
        assertNotNull(itemList);
        assertEquals(1, itemList.size());
        assertEquals("MAD", itemList.get(0).get("currency"));
        assertEquals("MAD", fetched.getBody().get("currency"));
    }

    @Test
    void responseCarriesTheLineCurrency() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID id = createId(
                admin.token(),
                "Berlin monitors",
                List.of(Map.of(
                        "description", "Dell U2723QE", "quantity", 2, "unitPriceMinor", 45000, "currency", "EUR")));

        ResponseEntity<Map> fetched = get("/api/v1/purchase-requests/" + id, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, fetched.getStatusCode());
        assertNotNull(fetched.getBody());
        assertEquals("EUR", fetched.getBody().get("currency"));
    }

    @Test
    void itemsLinkToTenantSuppliersOnly() {
        Fixture tenantA = provision(uniqueSlug("acme"));
        Fixture tenantB = provision(uniqueSlug("globex"));
        UUID supplier = createSupplier(tenantA.token(), "Acme Parts");
        UUID request = createId(tenantB.token(), "Laptops", null);

        ResponseEntity<String> foreign = post(
                "/api/v1/purchase-requests/" + request + "/items",
                tenantB.token(),
                Map.of("description", "Cable", "quantity", 2, "unitPriceMinor", 1500, "supplierId", supplier),
                String.class);
        assertEquals(HttpStatus.NOT_FOUND, foreign.getStatusCode());

        UUID ownSupplier = createSupplier(tenantB.token(), "Globex Goods");
        ResponseEntity<Map> linked = post(
                "/api/v1/purchase-requests/" + request + "/items",
                tenantB.token(),
                Map.of("description", "Cable", "quantity", 2, "unitPriceMinor", 1500, "supplierId", ownSupplier),
                Map.class);
        assertEquals(HttpStatus.CREATED, linked.getStatusCode());
        assertNotNull(linked.getBody());
        assertEquals(ownSupplier.toString(), linked.getBody().get("supplierId"));
    }

    @Test
    void requestsAreInvisibleAcrossTenants() {
        Fixture tenantA = provision(uniqueSlug("acme"));
        Fixture tenantB = provision(uniqueSlug("globex"));
        UUID id = createId(tenantA.token(), "Laptops", null);

        assertEquals(
                HttpStatus.NOT_FOUND,
                get("/api/v1/purchase-requests/" + id, tenantB.token(), String.class)
                        .getStatusCode());

        ResponseEntity<Map> list = get("/api/v1/purchase-requests", tenantB.token(), Map.class);
        assertEquals(HttpStatus.OK, list.getStatusCode());
        assertNotNull(list.getBody());
        assertTrue(((List<?>) list.getBody().get("content")).isEmpty());
    }

    private Fixture provision(String slug) {
        ResponseEntity<AuthResponse> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        "boss@" + slug + ".test",
                        "password",
                        "correct-horse-123",
                        "tenantSlug",
                        slug,
                        "tenantName",
                        "Workspace " + slug),
                AuthResponse.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return new Fixture(slug, response.getBody().accessToken());
    }

    private UUID createId(String token, String title, List<Map<String, Object>> items) {
        java.util.Map<String, Object> body = new java.util.HashMap<>();
        body.put("title", title);
        if (items != null) {
            body.put("items", items);
        }
        ResponseEntity<Map> response = create(token, "key-" + UUID.randomUUID(), body);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private AuthResponse member(Fixture admin, String email) {
        ResponseEntity<Map> created = rest.exchange(
                "/api/v1/users",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("email", email, "password", "correct-horse-123", "roleNames", List.of("MEMBER")),
                        bearer(admin.token())),
                Map.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        ResponseEntity<AuthResponse> login = rest.postForEntity(
                "/api/v1/auth/login",
                Map.of("email", email, "password", "correct-horse-123", "tenantSlug", admin.slug()),
                AuthResponse.class);
        assertEquals(HttpStatus.OK, login.getStatusCode());
        assertNotNull(login.getBody());
        return login.getBody();
    }

    private ResponseEntity<Map> create(String token, String key, Object body) {
        org.springframework.http.HttpHeaders headers = bearer(token);
        headers.set("Idempotency-Key", key);
        return rest.exchange("/api/v1/purchase-requests", HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);
    }

    private UUID createSupplier(String token, String name) {
        ResponseEntity<Map> response = rest.exchange(
                "/api/v1/suppliers", HttpMethod.POST, new HttpEntity<>(Map.of("name", name), bearer(token)), Map.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private <T> ResponseEntity<T> post(String url, String token, Object body, Class<T> type) {
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), type);
    }

    private record Fixture(String slug, String token) {}
}
