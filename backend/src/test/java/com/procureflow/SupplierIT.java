package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

import com.procureflow.identity.api.AuthResponse;
import com.procureflow.identity.application.MailPort;
import com.procureflow.supplier.domain.SupplierContact;
import com.procureflow.supplier.infrastructure.SupplierContactRepository;
import com.procureflow.supplier.infrastructure.SupplierRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Supplier management journeys: tenant-scoped CRUD, role gates, the
 * single-primary-contact invariant, category assignment with in-use
 * protection, and monthly scorecards.
 */
class SupplierIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgresContainer();

    @MockitoBean
    private MailPort mail;

    @Autowired
    private SupplierContactRepository contacts;

    @Autowired
    private SupplierRepository suppliers;

    @Test
    void adminCanManageSuppliersEndToEnd() {
        Fixture admin = provision(uniqueSlug("acme"));

        UUID id = createSupplier(admin.token(), "Acme Parts");
        assertEquals(
                HttpStatus.OK,
                get("/api/v1/suppliers/" + id, admin.token(), String.class).getStatusCode());

        ResponseEntity<String> duplicate =
                post("/api/v1/suppliers", admin.token(), Map.of("name", "Acme Parts"), String.class);
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());

        ResponseEntity<String> search = get("/api/v1/suppliers?q=acme", admin.token(), String.class);
        assertEquals(HttpStatus.OK, search.getStatusCode());
        assertNotNull(search.getBody());
        assertTrue(search.getBody().contains("Acme Parts"));
    }

    @Test
    void memberCanReadButNotWrite() {
        Fixture admin = provision(uniqueSlug("acme"));
        AuthResponse member = joinAsMember(admin, "min@" + admin.slug() + ".test");

        assertEquals(
                HttpStatus.OK,
                get("/api/v1/suppliers", member.accessToken(), String.class).getStatusCode());

        ResponseEntity<String> denied =
                post("/api/v1/suppliers", member.accessToken(), Map.of("name", "Rogue"), String.class);
        assertEquals(HttpStatus.FORBIDDEN, denied.getStatusCode());
    }

    @Test
    void officerCanWriteSuppliers() {
        Fixture admin = provision(uniqueSlug("acme"));
        String email = "officer@" + admin.slug() + ".test";
        post(
                "/api/v1/users",
                admin.token(),
                Map.of("email", email, "password", "correct-horse-123", "roleNames", List.of("OFFICER")),
                String.class);
        AuthResponse officer = login(email, null);

        ResponseEntity<Map> created =
                post("/api/v1/suppliers", officer.accessToken(), Map.of("name", "Officer Supply"), Map.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
    }

    @Test
    void suppliersAreInvisibleAcrossTenants() {
        Fixture tenantA = provision(uniqueSlug("acme"));
        Fixture tenantB = provision(uniqueSlug("globex"));
        UUID id = createSupplier(tenantA.token(), "Acme Parts");

        assertEquals(
                HttpStatus.NOT_FOUND,
                get("/api/v1/suppliers/" + id, tenantB.token(), String.class).getStatusCode());

        ResponseEntity<String> list = get("/api/v1/suppliers", tenantB.token(), String.class);
        assertEquals(HttpStatus.OK, list.getStatusCode());
        assertNotNull(list.getBody());
        assertTrue(!list.getBody().contains("Acme Parts"));
    }

    @Test
    void onlyOnePrimaryContactPerSupplier() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");

        post(
                "/api/v1/suppliers/" + supplier + "/contacts",
                admin.token(),
                Map.of("name", "First", "primary", true),
                String.class);
        post(
                "/api/v1/suppliers/" + supplier + "/contacts",
                admin.token(),
                Map.of("name", "Second", "primary", true),
                String.class);

        ResponseEntity<List> contacts = get("/api/v1/suppliers/" + supplier + "/contacts", admin.token(), List.class);
        assertEquals(HttpStatus.OK, contacts.getStatusCode());
        assertNotNull(contacts.getBody());
        assertEquals(2, contacts.getBody().size());
        long primaries = contacts.getBody().stream()
                .filter(c -> Boolean.TRUE.equals(((Map<?, ?>) c).get("primary")))
                .count();
        assertEquals(1, primaries);
    }

    @Test
    void concurrentDuplicateCreatesYieldOneSupplier() throws Exception {
        Fixture admin = provision(uniqueSlug("acme"));
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<Map>> first = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return post("/api/v1/suppliers", admin.token(), Map.of("name", "Racer"), Map.class);
            };
            Callable<ResponseEntity<Map>> second = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return post("/api/v1/suppliers", admin.token(), Map.of("name", "Racer"), Map.class);
            };
            Future<ResponseEntity<Map>> racerA = pool.submit(first);
            Future<ResponseEntity<Map>> racerB = pool.submit(second);
            gate.countDown();

            // Whatever the interleaving — pre-check or unique net — exactly
            // one create wins and the loser answers 409, never 500.
            var statusA = racerA.get(60, TimeUnit.SECONDS).getStatusCode();
            var statusB = racerB.get(60, TimeUnit.SECONDS).getStatusCode();
            assertTrue((statusA == HttpStatus.CREATED && statusB == HttpStatus.CONFLICT)
                    || (statusA == HttpStatus.CONFLICT && statusB == HttpStatus.CREATED));

            ResponseEntity<Map> search = get("/api/v1/suppliers?q=Racer", admin.token(), Map.class);
            assertEquals(HttpStatus.OK, search.getStatusCode());
            assertNotNull(search.getBody());
            assertEquals(1, ((List<?>) search.getBody().get("content")).size());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentPrimaryContactsYieldOnePrimary() throws Exception {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<Map>> first = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return post(
                        "/api/v1/suppliers/" + supplier + "/contacts",
                        admin.token(),
                        Map.of("name", "Racer One", "primary", true),
                        Map.class);
            };
            Callable<ResponseEntity<Map>> second = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return post(
                        "/api/v1/suppliers/" + supplier + "/contacts",
                        admin.token(),
                        Map.of("name", "Racer Two", "primary", true),
                        Map.class);
            };
            Future<ResponseEntity<Map>> racerA = pool.submit(first);
            Future<ResponseEntity<Map>> racerB = pool.submit(second);
            gate.countDown();

            // Either serialization (both 201, second unset wins) or a lost
            // race (201 + 409 from the partial unique index): both converge
            // on one primary, and neither may fail any other way.
            var statusA = racerA.get(60, TimeUnit.SECONDS).getStatusCode();
            var statusB = racerB.get(60, TimeUnit.SECONDS).getStatusCode();
            assertTrue(statusA == HttpStatus.CREATED || statusA == HttpStatus.CONFLICT);
            assertTrue(statusB == HttpStatus.CREATED || statusB == HttpStatus.CONFLICT);

            ResponseEntity<List> contacts =
                    get("/api/v1/suppliers/" + supplier + "/contacts", admin.token(), List.class);
            assertEquals(HttpStatus.OK, contacts.getStatusCode());
            assertNotNull(contacts.getBody());
            long primaries = contacts.getBody().stream()
                    .filter(c -> Boolean.TRUE.equals(((Map<?, ?>) c).get("primary")))
                    .count();
            assertEquals(1, primaries);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void primaryGuardRejectsDualPrimariesAtTheDatabase() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");

        SupplierContact first =
                contacts.saveAndFlush(new SupplierContact(suppliers.getReferenceById(supplier), "First"));
        first.setPrimary(true);
        contacts.saveAndFlush(first);

        SupplierContact second =
                contacts.saveAndFlush(new SupplierContact(suppliers.getReferenceById(supplier), "Second"));
        second.setPrimary(true);
        var violation = assertThrows(DataIntegrityViolationException.class, () -> contacts.saveAndFlush(second));
        assertTrue(violation.getMessage() != null
                && violation.getMessage().contains("uq_supplier_contacts_supplier_primary"));
    }

    @Test
    void categoriesAssignReplaceAndProtectInUse() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");
        UUID hardware = createCategory(admin.token(), "Hardware");
        UUID catering = createCategory(admin.token(), "Catering");

        ResponseEntity<List> assigned = post(
                "/api/v1/suppliers/" + supplier + "/categories",
                admin.token(),
                Map.of("categoryIds", List.of(hardware, catering)),
                List.class);
        assertEquals(HttpStatus.OK, assigned.getStatusCode());
        assertNotNull(assigned.getBody());
        assertEquals(2, assigned.getBody().size());

        ResponseEntity<List> replaced = post(
                "/api/v1/suppliers/" + supplier + "/categories",
                admin.token(),
                Map.of("categoryIds", List.of(catering)),
                List.class);
        assertEquals(HttpStatus.OK, replaced.getStatusCode());
        assertNotNull(replaced.getBody());
        assertEquals(1, replaced.getBody().size());

        ResponseEntity<String> inUse = delete("/api/v1/supplier-categories/" + catering, admin.token());
        assertEquals(HttpStatus.CONFLICT, inUse.getStatusCode());

        assertEquals(
                HttpStatus.NO_CONTENT,
                delete("/api/v1/supplier-categories/" + hardware, admin.token()).getStatusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void summariesAndCategoryFilterWorkInOneRead() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");
        UUID hardware = createCategory(admin.token(), "Hardware");
        post(
                "/api/v1/suppliers/" + supplier + "/categories",
                admin.token(),
                Map.of("categoryIds", List.of(hardware)),
                List.class);
        post(
                "/api/v1/suppliers/" + supplier + "/contacts",
                admin.token(),
                Map.of("name", "Ada", "email", "ada@acme.test", "primary", true),
                Map.class);
        post(
                "/api/v1/suppliers/" + supplier + "/performances",
                admin.token(),
                Map.of("period", "2026-09", "onTimeRate", 90.0),
                Map.class);

        ResponseEntity<List> summaries = get("/api/v1/suppliers/summaries?ids=" + supplier, admin.token(), List.class);
        assertEquals(HttpStatus.OK, summaries.getStatusCode());
        assertNotNull(summaries.getBody());
        assertEquals(1, summaries.getBody().size());
        Map<String, Object> row = (Map<String, Object>) summaries.getBody().get(0);
        assertEquals(supplier.toString(), row.get("id"));
        assertEquals("Ada", ((Map<String, Object>) row.get("primaryContact")).get("name"));
        assertEquals(1, ((List<?>) row.get("categories")).size());
        assertEquals(90.0, ((Number) row.get("averageOnTime")).doubleValue());

        ResponseEntity<Map> filtered = get("/api/v1/suppliers?categoryId=" + hardware, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, filtered.getStatusCode());
        assertNotNull(filtered.getBody());
        assertEquals(1, ((List<?>) filtered.getBody().get("content")).size());

        ResponseEntity<Map> other = get("/api/v1/suppliers?categoryId=" + UUID.randomUUID(), admin.token(), Map.class);
        assertEquals(HttpStatus.OK, other.getStatusCode());
        assertNotNull(other.getBody());
        assertEquals(0, ((List<?>) other.getBody().get("content")).size());
    }

    @Test
    void scorecardsAreMonthlyUniqueAndValidated() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");

        ResponseEntity<Map> recorded = post(
                "/api/v1/suppliers/" + supplier + "/performances",
                admin.token(),
                Map.of("period", "2026-09", "onTimeRate", 97.5, "qualityScore", 88.0),
                Map.class);
        assertEquals(HttpStatus.CREATED, recorded.getStatusCode());

        ResponseEntity<String> duplicate = post(
                "/api/v1/suppliers/" + supplier + "/performances",
                admin.token(),
                Map.of("period", "2026-09"),
                String.class);
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());

        ResponseEntity<String> badPeriod = post(
                "/api/v1/suppliers/" + supplier + "/performances",
                admin.token(),
                Map.of("period", "September"),
                String.class);
        assertEquals(HttpStatus.BAD_REQUEST, badPeriod.getStatusCode());

        ResponseEntity<List> history =
                get("/api/v1/suppliers/" + supplier + "/performances", admin.token(), List.class);
        assertEquals(HttpStatus.OK, history.getStatusCode());
        assertNotNull(history.getBody());
        assertEquals(1, history.getBody().size());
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

    private AuthResponse joinAsMember(Fixture admin, String email) {
        ResponseEntity<AuthResponse> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        email,
                        "password",
                        "correct-horse-123",
                        "tenantSlug",
                        admin.slug(),
                        "inviteToken",
                        inviteToken(admin.token(), email)),
                AuthResponse.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return response.getBody();
    }

    private String inviteToken(String adminToken, String email) {
        ResponseEntity<Map> invited = rest.exchange(
                "/api/v1/invites",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "roleNames", List.of("MEMBER")), bearer(adminToken)),
                Map.class);
        assertEquals(HttpStatus.CREATED, invited.getStatusCode());
        ArgumentCaptor<MailPort.OutgoingMail> sent = ArgumentCaptor.forClass(MailPort.OutgoingMail.class);
        verify(mail, org.mockito.Mockito.atLeastOnce()).send(sent.capture());
        return sent.getAllValues().stream()
                .filter(message -> message.to().equals(email))
                .reduce((first, second) -> second)
                .map(message -> {
                    Matcher matcher = Pattern.compile("invite=([A-Za-z0-9_-]+)").matcher(message.textBody());
                    assertTrue(matcher.find());
                    return matcher.group(1);
                })
                .orElseThrow();
    }

    private AuthResponse login(String email, String tenantSlug) {
        Map<String, String> body = new java.util.HashMap<>();
        body.put("email", email);
        body.put("password", "correct-horse-123");
        if (tenantSlug != null) {
            body.put("tenantSlug", tenantSlug);
        }
        ResponseEntity<AuthResponse> response = rest.postForEntity("/api/v1/auth/login", body, AuthResponse.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        return response.getBody();
    }

    private UUID createSupplier(String token, String name) {
        ResponseEntity<Map> response = post("/api/v1/suppliers", token, Map.of("name", name), Map.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private UUID createCategory(String token, String name) {
        ResponseEntity<Map> response = post("/api/v1/supplier-categories", token, Map.of("name", name), Map.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private <T> ResponseEntity<T> post(String url, String token, Object body, Class<T> type) {
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), type);
    }

    private ResponseEntity<String> delete(String url, String token) {
        return rest.exchange(url, HttpMethod.DELETE, new HttpEntity<>(bearer(token)), String.class);
    }

    private record Fixture(String slug, String token) {}
}
