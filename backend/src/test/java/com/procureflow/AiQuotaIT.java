package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.procureflow.ai.application.AiCompletionResult;
import com.procureflow.ai.application.AiQuotaService;
import com.procureflow.identity.api.AuthResponse;
import com.procureflow.shared.web.ApiException;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real-database proof for the quota gate: reservations cannot exceed the cap,
 * a failed reservation leaves the budget untouched, and settling replaces the
 * estimate with the provider's actual token count.
 */
@TestPropertySource(properties = "app.ai.monthly-token-cap=2000")
class AiQuotaIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = postgresContainer();

    @Autowired
    private AiQuotaService quota;

    @Test
    void reservationsStopAtTheCapAndSettlingReleasesTheDifference() {
        String slug = provision();

        AiQuotaService.Reservation first = quota.reserve(slug, "system", "user", 500);
        quota.reserve(slug, "system", "user", 500);
        quota.reserve(slug, "system", "user", 500);

        ApiException blocked = assertThrows(ApiException.class, () -> quota.reserve(slug, "system", "user", 500));
        assertEquals(429, blocked.getStatus().value());
        assertEquals("AI_QUOTA_EXCEEDED", blocked.getCode());

        // 42 real tokens replace the 636-token estimate, so the next small
        // reservation fits again. The estimate is conservative, not a charge.
        quota.record(first, "copilot", new AiCompletionResult("answer", "fake-test", 12, 30));
        AiQuotaService.Reservation afterSettle = quota.reserve(slug, "system", "user", 500);
        assertNotNull(afterSettle);
    }

    @Test
    void concurrentReservationsCannotBothPassTheLastSlot() throws Exception {
        String slug = provision();
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> left = pool.submit(() -> attempt(slug, start));
            Future<Boolean> right = pool.submit(() -> attempt(slug, start));
            start.countDown();
            int granted = (left.get(10, TimeUnit.SECONDS) ? 1 : 0) + (right.get(10, TimeUnit.SECONDS) ? 1 : 0);
            assertEquals(1, granted, "the conditional update must grant exactly one last slot");
        } finally {
            pool.shutdownNow();
        }
    }

    private boolean attempt(String slug, CountDownLatch start) throws InterruptedException {
        start.await();
        try {
            // 1000 output tokens + overhead is more than half the 2000 cap.
            quota.reserve(slug, "system", "user", 1000);
            return true;
        } catch (ApiException e) {
            return false;
        }
    }

    private String provision() {
        String slug = uniqueSlug("quota");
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
        return slug;
    }
}
