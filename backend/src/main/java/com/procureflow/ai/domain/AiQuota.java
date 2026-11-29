package com.procureflow.ai.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Monthly token budget for one tenant. A call reserves a conservative upper
 * bound before reaching the provider, then settles the real usage when the
 * answer arrives. The row is updated with conditional SQL, never read-then-
 * write, so concurrent calls cannot both pass a spent cap.
 */
@Entity
@Table(
        name = "ai_quota",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_ai_quota_tenant_period",
                columnNames = {"tenant_id", "period_start"}))
public class AiQuota {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "used_tokens", nullable = false)
    private long usedTokens;

    @Column(name = "reserved_tokens", nullable = false)
    private long reservedTokens;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AiQuota() {
        // JPA only; rows are created by the atomic insert in the repository.
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public LocalDate getPeriodStart() {
        return periodStart;
    }

    public long getUsedTokens() {
        return usedTokens;
    }

    public long getReservedTokens() {
        return reservedTokens;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
