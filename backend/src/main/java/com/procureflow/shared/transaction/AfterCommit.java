package com.procureflow.shared.transaction;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Runs side effects that must not hold a database transaction open: mail
 * submission, provider calls, and similar remote work. When a transaction is
 * active the action runs in {@code afterCommit}; otherwise it runs
 * immediately. The callback never runs on rollback, so a failed business
 * write cannot send mail about work that never happened.
 */
public final class AfterCommit {

    private AfterCommit() {
        // static only
    }

    public static void run(Runnable action) {
        if (action == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
