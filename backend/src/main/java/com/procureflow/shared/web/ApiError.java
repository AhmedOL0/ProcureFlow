package com.procureflow.shared.web;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;

/**
 * Consistent error envelope for every API failure, as documented in
 * {@code docs/api/README.md}. Never carries stack traces or secrets.
 */
public record ApiError(
        String code,
        String message,
        Map<String, String> details,
        String traceId,
        Instant timestamp) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Map.of(), currentTraceId(), Instant.now());
    }

    public static ApiError of(String code, String message, Map<String, String> details) {
        return new ApiError(code, message, details, currentTraceId(), Instant.now());
    }

    /**
     * The id CorrelationFilter already put on the response header and in the
     * logging MDC, so support can match the body to the log line. A random
     * fallback keeps errors raised outside a request traceable.
     */
    private static String currentTraceId() {
        String current = MDC.get("traceId");
        return current == null || current.isBlank() ? UUID.randomUUID().toString() : current;
    }
}
