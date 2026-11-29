package com.procureflow.approval.application;

import java.time.Instant;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Hourly driver for approval escalation: overdue steps move to the next
 * level. Each batch is a separate transaction and a separate database
 * connection, so a large backlog cannot pin one transaction for the whole
 * sweep. Reads and decisions also escalate lazily, so this job is a backstop,
 * not the mechanism tests rely on.
 */
@Component
public class EscalationScheduler {

    private static final int BATCH_SIZE = 100;
    private static final int MAX_BATCHES = 100;

    private final ApprovalService approvals;

    public EscalationScheduler(ApprovalService approvals) {
        this.approvals = approvals;
    }

    @Scheduled(fixedDelay = 3600000)
    public void escalateOverdue() {
        Instant now = Instant.now();
        for (int batch = 0; batch < MAX_BATCHES; batch++) {
            if (approvals.escalateBatch(now, BATCH_SIZE) < BATCH_SIZE) {
                return;
            }
        }
    }
}
