package com.procureflow.audit.application;

import com.procureflow.audit.domain.AuditEvent;
import com.procureflow.audit.domain.AuditOutboxEvent;
import com.procureflow.audit.infrastructure.AuditEventRepository;
import com.procureflow.audit.infrastructure.AuditOutboxRepository;
import com.procureflow.organization.application.TenantProvisioning;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Durable relay for the audit outbox. Each row is delivered in its own
 * transaction: the audit event insert and the outbox delete commit together,
 * so a crash leaves the row for a retry and never loses the obligation.
 * Failures stay in the outbox with exponential backoff and increment a counter
 * that the Prometheus alert watches.
 *
 * <p>The after-commit hook delivers the row right away, which keeps audit
 * reads current for the request that caused them; the scheduled sweep is the
 * retry backstop and also covers events published outside a transaction.
 */
@Service
public class AuditOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(AuditOutboxRelay.class);

    private static final long MAX_BACKOFF_SECONDS = 3600;
    private static final int MAX_BATCHES = 20;

    private final AuditOutboxRepository outbox;
    private final AuditEventRepository events;
    private final TenantProvisioning tenants;
    private final TransactionTemplate tx;
    private final Counter relayed;
    private final Counter failed;
    private final AtomicLong oldestAgeSeconds = new AtomicLong();

    public AuditOutboxRelay(
            AuditOutboxRepository outbox,
            AuditEventRepository events,
            TenantProvisioning tenants,
            PlatformTransactionManager transactionManager,
            MeterRegistry meters) {
        this.outbox = outbox;
        this.events = events;
        this.tenants = tenants;
        this.tx = new TransactionTemplate(transactionManager);
        // AFTER_COMMIT runs while the completed transaction is still bound to
        // the thread; REQUIRES_NEW suspends it and starts the relay cleanly.
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.relayed = meters.counter("procureflow.audit.outbox.relayed");
        this.failed = meters.counter("procureflow.audit.outbox.failed");
        Gauge.builder("procureflow.audit.outbox.oldest.age", oldestAgeSeconds, AtomicLong::get)
                .baseUnit("seconds")
                .description("Age of the oldest undelivered audit outbox row")
                .register(meters);
    }

    /**
     * Drains up to {@code limit} rows per batch, then stops when a batch is
     * short, empty, or produced no delivery (permanent failures wait for
     * their backoff instead of spinning). The batch cap keeps a large backlog
     * from monopolizing the shared scheduler thread; the next sweep continues.
     */
    public int drain(int limit) {
        if (limit < 1) {
            return 0;
        }
        int total = 0;
        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            List<UUID> due = outbox.findDueIds(Instant.now(), PageRequest.of(0, limit));
            if (due.isEmpty()) {
                break;
            }
            int delivered = 0;
            for (UUID id : due) {
                if (deliver(id)) {
                    delivered += 1;
                }
            }
            total += delivered;
            if (due.size() < limit || delivered == 0) {
                break;
            }
        }
        refreshOldestAge();
        return total;
    }

    /**
     * Fast path: the outbox row is committed with the business change, so it
     * is available here. A failure is left for the scheduled sweep.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void relayCommitted(AuditTrailLogged event) {
        try {
            deliver(event.eventId());
        } catch (RuntimeException e) {
            log.warn("Immediate audit delivery failed for action {}; the scheduler will retry", event.action());
        }
    }

    private boolean deliver(UUID id) {
        try {
            Boolean delivered = tx.execute(status -> deliverInTransaction(id));
            if (Boolean.TRUE.equals(delivered)) {
                relayed.increment();
                return true;
            }
            return false;
        } catch (RuntimeException e) {
            // Count before the retry write: a database fault can also block
            // the failure-state update, and the alert must still see it.
            failed.increment();
            recordFailure(id, e);
            return false;
        }
    }

    private boolean deliverInTransaction(UUID id) {
        Instant now = Instant.now();
        AuditOutboxEvent pending = outbox.lockById(id).orElse(null);
        if (pending == null || pending.getNextAttemptAt().isAfter(now)) {
            return false;
        }
        events.save(new AuditEvent(
                tenants.requireTenantId(pending.getTenantSlug()),
                pending.getActorId(),
                pending.getAction(),
                pending.getEntityType(),
                pending.getEntityId(),
                pending.getBeforeJson(),
                pending.getAfterJson(),
                pending.getOccurredAt()));
        outbox.delete(pending);
        return true;
    }

    /**
     * The failed delivery transaction rolled back, so the counter update and
     * the retry schedule need their own transaction.
     */
    private void recordFailure(UUID id, RuntimeException error) {
        String message =
                error.getClass().getSimpleName() + (error.getMessage() == null ? "" : ": " + error.getMessage());
        try {
            Failure recorded = tx.execute(status -> {
                AuditOutboxEvent pending = outbox.lockById(id).orElse(null);
                if (pending == null) {
                    return null;
                }
                int attempts = pending.getAttempts() + 1;
                long delaySeconds = Math.min(MAX_BACKOFF_SECONDS, 5L << Math.min(attempts - 1, 10));
                pending.failed(message, Instant.now().plusSeconds(delaySeconds));
                outbox.save(pending);
                return new Failure(pending.getAction(), attempts, pending.getLastError());
            });
            if (recorded != null) {
                log.error(
                        "Audit outbox delivery failed for action {} (attempt {}): {}",
                        recorded.action(),
                        recorded.attempts(),
                        recorded.error());
            }
        } catch (RuntimeException persistenceError) {
            log.error("Audit outbox failure state could not be persisted", persistenceError);
        }
        refreshOldestAge();
    }

    private void refreshOldestAge() {
        try {
            Instant oldest = outbox.oldestOccurredAt();
            oldestAgeSeconds.set(
                    oldest == null
                            ? 0
                            : Math.max(
                                    0, Duration.between(oldest, Instant.now()).getSeconds()));
        } catch (RuntimeException e) {
            // A metrics refresh must never break the relay itself.
            log.debug("Audit outbox age gauge refresh failed", e);
        }
    }

    private record Failure(String action, int attempts, String error) {}
}
