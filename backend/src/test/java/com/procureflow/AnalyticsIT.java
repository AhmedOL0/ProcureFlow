package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;

import com.procureflow.identity.api.AuthResponse;
import com.procureflow.identity.application.MailPort;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Read-only KPIs: spend totals with category and monthly breakdowns,
 * supplier scorecard averages, approval queue depth and lead times.
 * Members may read; tenants never see each other's numbers.
 */
class AnalyticsIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgresContainer();

    @MockitoBean
    private MailPort mail;

    @Autowired
    private SessionFactory sessions;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void spendAggregatesAcrossTheFlow() {
        Fixture admin = provision(uniqueSlug("acme"));
        paidFlow(admin.token());

        ResponseEntity<Map> spend = get("/api/v1/analytics/spend", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, spend.getStatusCode());
        assertNotNull(spend.getBody());
        assertEquals(181300L, number(spend.getBody(), "requestedMinor"));
        assertEquals(181300L, number(spend.getBody(), "orderedMinor"));
        assertEquals(181300L, number(spend.getBody(), "invoicedMinor"));
        assertEquals(181300L, number(spend.getBody(), "paidMinor"));

        assertCategory(spend.getBody(), "Hardware", 179800L);
        assertCategory(spend.getBody(), "Accessories", 1500L);

        String month = YearMonth.now(ZoneOffset.UTC).toString();
        assertMonth(spend.getBody(), month, 181300L, 181300L, 181300L);
    }

    @Test
    void spendPeriodFilter() {
        Fixture admin = provision(uniqueSlug("acme"));
        paidFlow(admin.token());
        String month = YearMonth.now(ZoneOffset.UTC).toString();

        ResponseEntity<Map> filtered = get("/api/v1/analytics/spend?period=" + month, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, filtered.getStatusCode());
        assertNotNull(filtered.getBody());
        assertEquals(181300L, number(filtered.getBody(), "orderedMinor"));

        ResponseEntity<Map> empty = get("/api/v1/analytics/spend?period=2000-01", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, empty.getStatusCode());
        assertNotNull(empty.getBody());
        assertEquals(0L, number(empty.getBody(), "orderedMinor"));

        assertEquals(
                HttpStatus.BAD_REQUEST,
                get("/api/v1/analytics/spend?period=last-year", admin.token(), String.class)
                        .getStatusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void spendWithPeriodReadsOnlyThatMonth() {
        Fixture admin = provision(uniqueSlug("acme"));
        for (int flow = 1; flow <= 6; flow++) {
            paidFlow(admin.token(), "-" + flow);
        }
        backdateHalf(admin.slug());
        String month = YearMonth.now(ZoneOffset.UTC).toString();

        sessions.getStatistics().setStatisticsEnabled(true);
        sessions.getStatistics().clear();
        ResponseEntity<Map> filtered = get("/api/v1/analytics/spend?period=" + month, admin.token(), Map.class);
        assertEquals(HttpStatus.OK, filtered.getStatusCode());
        assertNotNull(filtered.getBody());
        assertEquals(3 * 181300L, number(filtered.getBody(), "orderedMinor"));
        assertEquals(3 * 181300L, number(filtered.getBody(), "paidMinor"));
        assertEquals(1, ((List<?>) filtered.getBody().get("byPeriod")).size());
        // Bounded by the month, not by tenant history: 3 of 6 flows load
        // (requests incl. items, orders incl. lines, invoices), plus tenant
        // resolution. The old full scan loads all 6 flows here.
        long loaded = sessions.getStatistics().getEntityLoadCount();
        assertTrue(loaded <= 30, "spend(period) loaded " + loaded + " entities for 3 flows");
        long queries = sessions.getStatistics().getQueryExecutionCount();
        assertTrue(queries <= 8, "spend(period) issued " + queries + " queries for 3 flows");

        ResponseEntity<Map> history = get("/api/v1/analytics/spend?period=2000-01", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, history.getStatusCode());
        assertNotNull(history.getBody());
        assertEquals(3 * 181300L, number(history.getBody(), "orderedMinor"));
        assertEquals(1, ((List<?>) history.getBody().get("byPeriod")).size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void spendAllTimeIsBounded() {
        Fixture admin = provision(uniqueSlug("acme"));
        for (int flow = 1; flow <= 6; flow++) {
            paidFlow(admin.token(), "-" + flow);
        }
        backdateHalf(admin.slug());
        String month = YearMonth.now(ZoneOffset.UTC).toString();

        sessions.getStatistics().setStatisticsEnabled(true);
        sessions.getStatistics().clear();
        ResponseEntity<Map> history = get("/api/v1/analytics/spend", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, history.getStatusCode());
        assertNotNull(history.getBody());
        // All six flows aggregate (three current, three backdated).
        assertEquals(6 * 181300L, number(history.getBody(), "requestedMinor"));
        assertEquals(6 * 181300L, number(history.getBody(), "orderedMinor"));
        assertEquals(6 * 181300L, number(history.getBody(), "paidMinor"));
        assertEquals(2, ((List<?>) history.getBody().get("byPeriod")).size());
        assertMonth(history.getBody(), month, 3 * 181300L, 3 * 181300L, 3 * 181300L);
        assertMonth(history.getBody(), "2000-01", 3 * 181300L, 3 * 181300L, 3 * 181300L);
        assertCategory(history.getBody(), "Hardware", 6 * 179800L);
        // DB-side sums and stamp projections: no item or line collections
        // load however large history grows. Measured 13 loads for 6 flows;
        // the old entity scan loads 60+ here and trips this gate.
        long loaded = sessions.getStatistics().getEntityLoadCount();
        assertTrue(loaded <= 20, "spend(all-time) loaded " + loaded + " entities for 6 flows");
        long queries = sessions.getStatistics().getQueryExecutionCount();
        assertTrue(queries <= 16, "spend(all-time) issued " + queries + " queries for 6 flows");
    }

    /**
     * Moves an arbitrary half of the tenant's chains into January 2000 so a
     * period filter has something to exclude. Same technique as the dev
     * seeder: services stamp "now", history is an explicit test step.
     */
    private void backdateHalf(String slug) {
        UUID tenant = jdbc.queryForObject("SELECT id FROM tenants WHERE slug = ?", UUID.class, slug);
        assertNotNull(tenant);
        String half = "SELECT id FROM purchase_requests WHERE tenant_id = '" + tenant + "' ORDER BY id LIMIT 3";
        String stamp = "TIMESTAMP '2000-01-15 12:00:00+00'";
        jdbc.update("UPDATE purchase_request_items SET created_at = " + stamp + " WHERE request_id IN (" + half + ")");
        jdbc.update("UPDATE purchase_orders SET created_at = " + stamp + " WHERE request_id IN (" + half + ")");
        jdbc.update("UPDATE purchase_order_items SET created_at = " + stamp
                + " WHERE order_id IN (SELECT id FROM purchase_orders WHERE request_id IN (" + half + "))");
        jdbc.update("UPDATE invoices SET created_at = " + stamp
                + " WHERE order_id IN (SELECT id FROM purchase_orders WHERE request_id IN (" + half + "))");
        jdbc.update("UPDATE invoice_lines SET created_at = " + stamp
                + " WHERE invoice_id IN (SELECT id FROM invoices WHERE order_id IN "
                + "(SELECT id FROM purchase_orders WHERE request_id IN (" + half + ")))");
        jdbc.update("UPDATE invoice_payments SET created_at = " + stamp
                + " WHERE invoice_id IN (SELECT id FROM invoices WHERE order_id IN "
                + "(SELECT id FROM purchase_orders WHERE request_id IN (" + half + ")))");
        jdbc.update("UPDATE purchase_requests SET created_at = " + stamp + " WHERE id IN (" + half + ")");
    }

    @Test
    void supplierScorecardAverages() {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = supplier(admin.token(), "Acme Parts");
        score(admin.token(), supplier, "2026-01", 80, 70);
        score(admin.token(), supplier, "2026-02", 100, 90);

        sessions.getStatistics().setStatisticsEnabled(true);
        sessions.getStatistics().clear();
        ResponseEntity<List> response = get("/api/v1/analytics/suppliers", admin.token(), List.class);
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(1, response.getBody().size());
        @SuppressWarnings("unchecked")
        Map<String, Object> row = (Map<String, Object>) response.getBody().get(0);
        assertEquals("Acme Parts", row.get("supplierName"));
        assertEquals(2, ((Number) row.get("periods")).intValue());
        assertEquals(90.0, ((Number) row.get("avgOnTime")).doubleValue());
        assertEquals(80.0, ((Number) row.get("avgQuality")).doubleValue());
        // DB-side grouping: one grouped row per supplier, no performance or
        // supplier entities load however many periods exist.
        long loaded = sessions.getStatistics().getEntityLoadCount();
        assertTrue(loaded <= 5, "suppliers loaded " + loaded + " entities for 1 supplier");
        long queries = sessions.getStatistics().getQueryExecutionCount();
        assertTrue(queries <= 5, "suppliers issued " + queries + " queries for 1 supplier");
    }

    @Test
    void approvalQueueAndLeadTimes() {
        Fixture admin = provision(uniqueSlug("acme"));
        paidFlow(admin.token());
        submitted(admin.token());
        // Pin the lead to exactly two hours so the average and max are
        // deterministic, locking the millis divisor end to end.
        UUID tenant = jdbc.queryForObject("SELECT id FROM tenants WHERE slug = ?", UUID.class, admin.slug());
        assertNotNull(tenant);
        jdbc.update(
                "UPDATE purchase_requests SET submitted_at = decided_at - INTERVAL '2 hours'"
                        + " WHERE tenant_id = ? AND decided_at IS NOT NULL",
                tenant);

        sessions.getStatistics().setStatisticsEnabled(true);
        sessions.getStatistics().clear();
        ResponseEntity<Map> kpis = get("/api/v1/analytics/approvals", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, kpis.getStatusCode());
        assertNotNull(kpis.getBody());
        assertEquals(1L, number(kpis.getBody(), "pending"));
        assertEquals(1L, number(kpis.getBody(), "decided"));
        assertEquals(2.0, ((Number) kpis.getBody().get("avgLeadHours")).doubleValue());
        assertEquals(2.0, ((Number) kpis.getBody().get("maxLeadHours")).doubleValue());
        // One grouped row from the DB: no request entities load however
        // large tenant history grows.
        long loaded = sessions.getStatistics().getEntityLoadCount();
        assertTrue(loaded <= 5, "approvals loaded " + loaded + " entities for 2 requests");
        long queries = sessions.getStatistics().getQueryExecutionCount();
        assertTrue(queries <= 5, "approvals issued " + queries + " queries for 2 requests");
    }

    @Test
    void membersReadButTenantsAreIsolated() {
        Fixture admin = provision(uniqueSlug("acme"));
        Fixture worker = join(admin);
        Fixture tenantB = provision(uniqueSlug("globex"));
        paidFlow(admin.token());

        assertEquals(
                HttpStatus.OK,
                get("/api/v1/analytics/spend", worker.token(), Map.class).getStatusCode());

        ResponseEntity<Map> foreign = get("/api/v1/analytics/spend", tenantB.token(), Map.class);
        assertEquals(HttpStatus.OK, foreign.getStatusCode());
        assertNotNull(foreign.getBody());
        assertEquals(0L, number(foreign.getBody(), "orderedMinor"));

        ResponseEntity<List> scores = get("/api/v1/analytics/suppliers", tenantB.token(), List.class);
        assertEquals(HttpStatus.OK, scores.getStatusCode());
        assertNotNull(scores.getBody());
        assertTrue(scores.getBody().isEmpty());
    }

    private long number(Map<String, Object> body, String key) {
        assertNotNull(body.get(key));
        return ((Number) body.get(key)).longValue();
    }

    @SuppressWarnings("unchecked")
    private void assertCategory(Map<String, Object> body, String name, long amount) {
        List<Map<String, Object>> categories = (List<Map<String, Object>>) body.get("byCategory");
        assertNotNull(categories);
        Map<String, Object> found = categories.stream()
                .filter(c -> name.equals(c.get("category")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing category " + name));
        assertEquals(amount, ((Number) found.get("amountMinor")).longValue());
    }

    @SuppressWarnings("unchecked")
    private void assertMonth(Map<String, Object> body, String period, long ordered, long invoiced, long paid) {
        List<Map<String, Object>> months = (List<Map<String, Object>>) body.get("byPeriod");
        assertNotNull(months);
        Map<String, Object> found = months.stream()
                .filter(m -> period.equals(m.get("period")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing period " + period));
        assertEquals(ordered, ((Number) found.get("orderedMinor")).longValue());
        assertEquals(invoiced, ((Number) found.get("invoicedMinor")).longValue());
        assertEquals(paid, ((Number) found.get("paidMinor")).longValue());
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

    private Fixture join(Fixture admin) {
        String email = "worker-" + UUID.randomUUID().toString().substring(0, 8) + "@" + admin.slug() + ".test";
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
        return new Fixture(admin.slug(), response.getBody().accessToken());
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

    private UUID supplier(String token, String name) {
        ResponseEntity<Map> response = rest.exchange(
                "/api/v1/suppliers", HttpMethod.POST, new HttpEntity<>(Map.of("name", name), bearer(token)), Map.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private void score(String token, UUID supplier, String period, int onTime, int quality) {
        ResponseEntity<Map> response = rest.exchange(
                "/api/v1/suppliers/" + supplier + "/performances",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("period", period, "onTimeRate", onTime, "qualityScore", quality), bearer(token)),
                Map.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
    }

    @Test
    @SuppressWarnings("unchecked")
    void mixedCurrenciesSplitInsteadOfMerging() {
        Fixture admin = provision(uniqueSlug("acme"));
        paidFlow(admin.token());
        // A euro draft needs no budget pot: the requested bucket is where
        // mixing shows first, and per-currency rows keep it honest.
        draft(admin.token(), "Serveurs", "Hardware", 1, 100000, "EUR");

        ResponseEntity<Map> spend = get("/api/v1/analytics/spend", admin.token(), Map.class);
        assertEquals(HttpStatus.OK, spend.getStatusCode());
        assertNotNull(spend.getBody());
        assertEquals(List.of("EUR", "MAD"), spend.getBody().get("currencies"));

        List<Map<String, Object>> byCurrency =
                (List<Map<String, Object>>) spend.getBody().get("byCurrency");
        assertNotNull(byCurrency);
        assertEquals(2, byCurrency.size());
        Map<String, Object> eur = byCurrency.stream()
                .filter(row -> "EUR".equals(row.get("currency")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing EUR breakdown"));
        assertEquals(100000L, ((Number) eur.get("requestedMinor")).longValue());
        assertEquals(0L, ((Number) eur.get("orderedMinor")).longValue());

        List<Map<String, Object>> categories =
                (List<Map<String, Object>>) spend.getBody().get("byCategory");
        assertNotNull(categories);
        assertTrue(categories.stream()
                .anyMatch(row -> "Hardware".equals(row.get("category"))
                        && "EUR".equals(row.get("currency"))
                        && ((Number) row.get("amountMinor")).longValue() == 100000L));
    }

    private UUID draft(String token, String title, String category, int quantity, long unitPrice, String currency) {
        ResponseEntity<Map> created = rest.exchange(
                "/api/v1/purchase-requests",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of(
                                "title",
                                title,
                                "items",
                                List.of(Map.of(
                                        "description", title + " line",
                                        "category", category,
                                        "quantity", quantity,
                                        "unitPriceMinor", unitPrice,
                                        "currency", currency))),
                        withIdempotency(token)),
                Map.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertNotNull(created.getBody());
        return UUID.fromString(created.getBody().get("id").toString());
    }

    private UUID submitted(String token) {
        ResponseEntity<Map> created = rest.exchange(
                "/api/v1/purchase-requests",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of(
                                "title",
                                "Laptops",
                                "items",
                                List.of(
                                        Map.of(
                                                "description",
                                                "ThinkPad",
                                                "category",
                                                "Hardware",
                                                "quantity",
                                                2,
                                                "unitPriceMinor",
                                                89900),
                                        Map.of(
                                                "description",
                                                "Cable",
                                                "category",
                                                "Accessories",
                                                "quantity",
                                                1,
                                                "unitPriceMinor",
                                                1500))),
                        withIdempotency(token)),
                Map.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertNotNull(created.getBody());
        UUID id = UUID.fromString(created.getBody().get("id").toString());
        assertEquals(
                HttpStatus.OK,
                post("/api/v1/purchase-requests/" + id + "/submit", token, Map.of(), Map.class)
                        .getStatusCode());
        return id;
    }

    private void paidFlow(String token) {
        paidFlow(token, "");
    }

    private void paidFlow(String token, String tag) {
        String requester = memberToken(token);
        UUID request = submitted(requester);
        assertEquals(
                HttpStatus.CREATED,
                rest.exchange(
                                "/api/v1/approvals/decisions",
                                HttpMethod.POST,
                                new HttpEntity<>(Map.of("requestId", request, "decision", "APPROVED"), bearer(token)),
                                Map.class)
                        .getStatusCode());
        UUID supplier = supplier(token, "Acme Parts" + tag);
        ResponseEntity<Map> order = rest.exchange(
                "/api/v1/purchase-orders",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("requestId", request, "supplierId", supplier), bearer(token)),
                Map.class);
        assertEquals(HttpStatus.CREATED, order.getStatusCode());
        assertNotNull(order.getBody());
        UUID orderId = UUID.fromString(order.getBody().get("id").toString());
        assertEquals(
                HttpStatus.OK,
                post("/api/v1/purchase-orders/" + orderId + "/send", token, Map.of(), Map.class)
                        .getStatusCode());

        ResponseEntity<Map> fetched = get("/api/v1/purchase-orders/" + orderId, token, Map.class);
        assertEquals(HttpStatus.OK, fetched.getStatusCode());
        assertNotNull(fetched.getBody());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> lines =
                (List<Map<String, Object>>) fetched.getBody().get("lines");
        assertNotNull(lines);
        List<Map<String, Object>> invoiceLines = lines.stream()
                .map(l -> Map.<String, Object>of("orderItemId", l.get("id"), "quantity", l.get("quantity")))
                .toList();
        ResponseEntity<Map> invoice = rest.exchange(
                "/api/v1/invoices",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("orderId", orderId, "number", "INV-1" + tag, "lines", invoiceLines), bearer(token)),
                Map.class);
        assertEquals(HttpStatus.CREATED, invoice.getStatusCode());
        assertNotNull(invoice.getBody());
        UUID invoiceId = UUID.fromString(invoice.getBody().get("id").toString());
        assertEquals(
                HttpStatus.OK,
                rest.exchange(
                                "/api/v1/invoices/" + invoiceId + "/payments",
                                HttpMethod.POST,
                                new HttpEntity<>(
                                        Map.of("amountMinor", 181300, "clientReference", "pay-" + UUID.randomUUID()),
                                        bearer(token)),
                                Map.class)
                        .getStatusCode());
    }

    private org.springframework.http.HttpHeaders withIdempotency(String token) {
        org.springframework.http.HttpHeaders headers = bearer(token);
        headers.set("Idempotency-Key", "key-" + UUID.randomUUID());
        return headers;
    }

    private <T> ResponseEntity<T> post(String url, String token, Object body, Class<T> type) {
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), type);
    }

    private record Fixture(String slug, String token) {}
}
