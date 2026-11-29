package com.procureflow.shared.web;

/**
 * One validation rule for client idempotency keys. The header is required on
 * creation endpoints, must carry content and must fit the database column.
 */
public final class IdempotencyKeys {

    public static final int MAX_LENGTH = 100;

    private IdempotencyKeys() {
        // constants and static validation only
    }

    public static String require(String key) {
        String normalized = key == null ? "" : key.trim();
        if (normalized.isEmpty()) {
            throw ApiException.badRequest(
                    "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must not be blank");
        }
        if (normalized.length() > MAX_LENGTH) {
            throw ApiException.badRequest(
                    "INVALID_IDEMPOTENCY_KEY",
                    "Idempotency-Key must be at most " + MAX_LENGTH + " characters");
        }
        return normalized;
    }
}
