package com.procureflow.audit.application;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Retry backstop for the audit outbox. The after-commit hook normally
 * delivers immediately; this sweep picks up rows left by transient faults,
 * events published outside a transaction, and anything an instance died on.
 */
@Component
public class AuditOutboxScheduler {

    private static final int BATCH_SIZE = 100;

    private final AuditOutboxRelay relay;

    public AuditOutboxScheduler(AuditOutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(
            fixedDelayString = "${app.audit.outbox.relay-interval-ms:5000}",
            initialDelayString = "${app.audit.outbox.relay-initial-delay-ms:15000}")
    public void relayDue() {
        relay.drain(BATCH_SIZE);
    }
}
