package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.procureflow.audit.application.AuditOutboxRelay;
import com.procureflow.audit.application.AuditService;
import com.procureflow.audit.application.AuditTrailLogged;
import com.procureflow.audit.domain.AuditOutboxEvent;
import com.procureflow.audit.infrastructure.AuditOutboxRepository;
import com.procureflow.identity.api.AuthResponse;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * The audit outbox guarantees the trail under transaction boundaries:
 * committed work leaves an obligation and delivers, rolled-back work leaves
 * nothing, and a failed delivery stays queued with backoff and a counter
 * alert instead of disappearing.
 */
class AuditOutboxIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = postgresContainer();

    @Autowired
    private ApplicationEventPublisher publisher;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private AuditOutboxRepository outbox;

    @Autowired
    private AuditOutboxRelay relay;

    @Autowired
    private AuditService audit;

    @Autowired
    private MeterRegistry meters;

    @Test
    void committedEventIsRelayedBeforeTheCallerReturns() {
        Fixture admin = provision(uniqueSlug("audit"));

        inTransaction(() -> publisher.publishEvent(AuditTrailLogged.now(
                admin.slug(),
                admin.userId(),
                "OUTBOX_COMMITTED",
                "outbox_test",
                null,
                null,
                Map.of("state", "committed"))));

        assertTrue(audit.page(admin.slug(), "outbox_test", null, "", 0, 10).content().stream()
                .anyMatch(row -> "OUTBOX_COMMITTED".equals(row.getAction())));
        assertTrue(outbox.findAll().stream().noneMatch(row -> "OUTBOX_COMMITTED".equals(row.getAction())));
    }

    @Test
    void readOnlyProducerStillLeavesAnObligation() {
        Fixture admin = provision(uniqueSlug("audit"));
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);

        readOnly.executeWithoutResult(status -> publisher.publishEvent(AuditTrailLogged.now(
                admin.slug(),
                admin.userId(),
                "OUTBOX_READ_ONLY",
                "outbox_test",
                null,
                null,
                Map.of("state", "exported"))));

        assertTrue(audit.page(admin.slug(), "outbox_test", null, "", 0, 10).content().stream()
                .anyMatch(row -> "OUTBOX_READ_ONLY".equals(row.getAction())));
        assertTrue(outbox.findAll().stream().noneMatch(row -> "OUTBOX_READ_ONLY".equals(row.getAction())));
    }

    @Test
    void rolledBackEventLeavesNoObligation() {
        Fixture admin = provision(uniqueSlug("audit"));

        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            publisher.publishEvent(AuditTrailLogged.now(
                    admin.slug(), admin.userId(), "OUTBOX_ROLLED_BACK", "outbox_test", null, null, Map.of()));
            status.setRollbackOnly();
        });

        assertTrue(audit.page(admin.slug(), "outbox_test", null, "", 0, 10).content().stream()
                .noneMatch(row -> "OUTBOX_ROLLED_BACK".equals(row.getAction())));
        assertTrue(outbox.findAll().stream().noneMatch(row -> "OUTBOX_ROLLED_BACK".equals(row.getAction())));
    }

    @Test
    void failedDeliveryStaysQueuedWithBackoffAndRaisesTheAlertCounter() {
        Fixture admin = provision(uniqueSlug("audit"));
        UUID id = UUID.randomUUID();
        outbox.save(new AuditOutboxEvent(
                id,
                "missing-" + UUID.randomUUID(),
                admin.userId(),
                "OUTBOX_BROKEN",
                "outbox_test",
                null,
                null,
                null,
                Instant.now()));
        double before = meters.counter("procureflow.audit.outbox.failed").count();

        relay.drain(100);

        AuditOutboxEvent stored = outbox.findById(id).orElseThrow();
        assertEquals(1, stored.getAttempts());
        assertNotNull(stored.getLastError());
        assertTrue(stored.getNextAttemptAt().isAfter(Instant.now()));
        assertTrue(meters.counter("procureflow.audit.outbox.failed").count() > before);

        // Clean up so the row cannot outlive this class's assertions.
        outbox.deleteById(id);
    }

    private void inTransaction(Runnable action) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> action.run());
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
        assertNotNull(response.getBody().user());
        return new Fixture(slug, response.getBody().user().id());
    }

    private record Fixture(String slug, UUID userId) {}
}
