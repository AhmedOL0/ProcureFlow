package com.procureflow.ai.application;

import com.procureflow.ai.domain.AiUsageRecord;
import com.procureflow.ai.infrastructure.AiQuotaRepository;
import com.procureflow.ai.infrastructure.AiUsageRecordRepository;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.shared.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Atomic monthly token budget plus metering. A call reserves a conservative
 * upper bound in its own short transaction, reaches the provider with no
 * transaction open, then settles the reservation with the real prompt and
 * completion counts. A provider failure releases the reservation. The cap
 * check and the increment are one conditional UPDATE, so two concurrent
 * calls cannot both pass the last slot.
 */
@Service
public class AiQuotaService {

    private static final long PROMPT_OVERHEAD_TOKENS = 128L;

    private final AiQuotaRepository quotas;
    private final AiUsageRecordRepository usage;
    private final TenantProvisioning tenants;
    private final long monthlyTokenCap;

    public AiQuotaService(
            AiQuotaRepository quotas,
            AiUsageRecordRepository usage,
            TenantProvisioning tenants,
            @Value("${app.ai.monthly-token-cap:1000000}") long monthlyTokenCap) {
        this.quotas = quotas;
        this.usage = usage;
        this.tenants = tenants;
        this.monthlyTokenCap = monthlyTokenCap;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Reservation reserve(String tenantSlug, String systemPrompt, String userPrompt, int maxTokens) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        LocalDate periodStart = YearMonth.now(ZoneOffset.UTC).atDay(1);
        Instant now = Instant.now();
        quotas.insertIfAbsent(UUID.randomUUID(), tenantId, periodStart, now);
        long reserved = estimate(systemPrompt, userPrompt, maxTokens);
        if (quotas.reserve(tenantId, periodStart, reserved, monthlyTokenCap, now) == 0) {
            throw ApiException.tooManyRequests(
                    "AI_QUOTA_EXCEEDED", "Monthly AI budget spent; try again next month");
        }
        return new Reservation(tenantId, periodStart, reserved);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Reservation reservation, String feature, AiCompletionResult result) {
        usage.save(new AiUsageRecord(
                reservation.tenantId(),
                feature,
                result.model(),
                Prompts.VERSION,
                result.promptTokens(),
                result.completionTokens()));
        quotas.settle(
                reservation.tenantId(),
                reservation.periodStart(),
                reservation.reservedTokens(),
                (long) result.promptTokens() + result.completionTokens(),
                Instant.now());
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void release(Reservation reservation) {
        quotas.release(
                reservation.tenantId(), reservation.periodStart(), reservation.reservedTokens(), Instant.now());
    }

    /**
     * Conservative upper bound: UTF-8 bytes are never fewer than BPE tokens
     * for the text, and the requested output budget is the model's hard cap.
     * Over-reserving briefly is safe; the settle step releases the difference.
     */
    public static long estimate(String systemPrompt, String userPrompt, int maxTokens) {
        long promptBytes = bytes(systemPrompt) + bytes(userPrompt);
        return promptBytes + maxTokens + PROMPT_OVERHEAD_TOKENS;
    }

    private static long bytes(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }

    public record Reservation(UUID tenantId, LocalDate periodStart, long reservedTokens) {
    }
}
