package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Uniqueness races answer an actionable 409, never a 500: categories,
 * departments, scorecards and workspace slugs all go through the same
 * client-conflict contract.
 */
class UniquenessConflictIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgresContainer();

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void throttlePurgeHasItsOwnIndex() {
        Integer index = jdbc.queryForObject(
                "select count(*) from pg_indexes where indexname = 'ix_auth_throttle_requested_at'", Integer.class);
        assertEquals(1, index);
    }

    @Test
    void duplicateCategoryIsAClientConflict() {
        Fixture admin = provision(uniqueSlug("acme"));
        assertEquals(
                HttpStatus.CREATED, createCategory(admin.token(), "Hardware").getStatusCode());
        ResponseEntity<Map> again = createCategory(admin.token(), "Hardware");
        assertEquals(HttpStatus.CONFLICT, again.getStatusCode());
        assertCode(again, "CATEGORY_EXISTS");
    }

    @Test
    void duplicateDepartmentIsAClientConflict() {
        Fixture admin = provision(uniqueSlug("acme"));
        assertEquals(
                HttpStatus.CREATED,
                createDepartment(admin.token(), "Engineering").getStatusCode());
        ResponseEntity<Map> again = createDepartment(admin.token(), "Engineering");
        assertEquals(HttpStatus.CONFLICT, again.getStatusCode());
        assertCode(again, "DEPARTMENT_EXISTS");
    }

    @Test
    void concurrentCategoryNamesYieldOneRowAndOneConflict() throws Exception {
        Fixture admin = provision(uniqueSlug("acme"));
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<Map>> attempt = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return createCategory(admin.token(), "Concurrent");
            };
            Future<ResponseEntity<Map>> first = pool.submit(attempt);
            Future<ResponseEntity<Map>> second = pool.submit(attempt);
            gate.countDown();
            var statuses = List.of(
                    first.get(60, TimeUnit.SECONDS).getStatusCode(),
                    second.get(60, TimeUnit.SECONDS).getStatusCode());
            assertTrue(statuses.contains(HttpStatus.CREATED));
            assertTrue(statuses.contains(HttpStatus.CONFLICT));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentScorecardsYieldOneRowAndOneConflict() throws Exception {
        Fixture admin = provision(uniqueSlug("acme"));
        UUID supplier = createSupplier(admin.token(), "Acme Parts");
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<Map>> attempt = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return post(
                        "/api/v1/suppliers/" + supplier + "/performances",
                        admin.token(),
                        Map.of("period", "2026-11", "onTimeRate", 90.0),
                        Map.class);
            };
            Future<ResponseEntity<Map>> first = pool.submit(attempt);
            Future<ResponseEntity<Map>> second = pool.submit(attempt);
            gate.countDown();
            var statuses = List.of(
                    first.get(60, TimeUnit.SECONDS).getStatusCode(),
                    second.get(60, TimeUnit.SECONDS).getStatusCode());
            assertTrue(statuses.contains(HttpStatus.CREATED));
            assertTrue(statuses.contains(HttpStatus.CONFLICT));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentWorkspaceSlugYieldsOneTenantAndOneConflict() throws Exception {
        String slug = uniqueSlug("race");
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<Map>> attempt = (Callable<ResponseEntity<Map>>) () -> {
                gate.await(30, TimeUnit.SECONDS);
                return rest.exchange(
                        "/api/v1/auth/register",
                        HttpMethod.POST,
                        new HttpEntity<>(Map.of(
                                "email",
                                "boss-" + UUID.randomUUID() + "@" + slug + ".test",
                                "password",
                                "correct-horse-123",
                                "tenantSlug",
                                slug,
                                "tenantName",
                                "Workspace " + slug)),
                        Map.class);
            };
            Future<ResponseEntity<Map>> first = pool.submit(attempt);
            Future<ResponseEntity<Map>> second = pool.submit(attempt);
            gate.countDown();
            ResponseEntity<Map> one = first.get(60, TimeUnit.SECONDS);
            ResponseEntity<Map> two = second.get(60, TimeUnit.SECONDS);
            var statuses = List.of(one.getStatusCode(), two.getStatusCode());
            assertTrue(statuses.contains(HttpStatus.CREATED));
            assertTrue(statuses.contains(HttpStatus.CONFLICT));
            ResponseEntity<Map> conflict = one.getStatusCode() == HttpStatus.CONFLICT ? one : two;
            assertCode(conflict, "TENANT_EXISTS");
        } finally {
            pool.shutdownNow();
        }
    }

    private void assertCode(ResponseEntity<Map> response, String code) {
        assertNotNull(response.getBody());
        assertEquals(code, response.getBody().get("code"));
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

    private ResponseEntity<Map> createCategory(String token, String name) {
        return post("/api/v1/supplier-categories", token, Map.of("name", name), Map.class);
    }

    private ResponseEntity<Map> createDepartment(String token, String name) {
        return post("/api/v1/departments", token, Map.of("name", name), Map.class);
    }

    private UUID createSupplier(String token, String name) {
        ResponseEntity<Map> response = post("/api/v1/suppliers", token, Map.of("name", name), Map.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private <T> ResponseEntity<T> post(String url, String token, Object body, Class<T> type) {
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), type);
    }

    private record Fixture(String slug, String token) {}
}
