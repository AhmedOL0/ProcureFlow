package com.procureflow.audit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * One pending audit write. The row lands in the same transaction as the
 * business change it describes, so a committed change always leaves a
 * durable audit obligation behind. The relay deletes the row only after the
 * corresponding {@link AuditEvent} is stored, and failed attempts stay here
 * with an attempt count and a retry time until they succeed.
 */
@Entity
@Table(name = "audit_outbox")
public class AuditOutboxEvent {

    @Id
    private UUID id;

    @Column(name = "tenant_slug", nullable = false, length = 80)
    private String tenantSlug;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(nullable = false, length = 100)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 60)
    private String entityType;

    @Column(name = "entity_id")
    private UUID entityId;

    @Column(name = "before_json", columnDefinition = "TEXT")
    private String beforeJson;

    @Column(name = "after_json", columnDefinition = "TEXT")
    private String afterJson;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    protected AuditOutboxEvent() {
        // JPA only
    }

    public AuditOutboxEvent(
            UUID id,
            String tenantSlug,
            UUID actorId,
            String action,
            String entityType,
            UUID entityId,
            String beforeJson,
            String afterJson,
            Instant occurredAt) {
        this.id = id;
        this.tenantSlug = tenantSlug;
        this.actorId = actorId;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.beforeJson = beforeJson;
        this.afterJson = afterJson;
        this.occurredAt = occurredAt;
        this.nextAttemptAt = occurredAt;
    }

    /** Records one failed delivery and the earliest time to try again. */
    public void failed(String error, Instant retryAt) {
        this.attempts += 1;
        this.lastError = error == null ? null : error.substring(0, Math.min(error.length(), 500));
        this.nextAttemptAt = retryAt;
    }

    public UUID getId() {
        return id;
    }

    public String getTenantSlug() {
        return tenantSlug;
    }

    public UUID getActorId() {
        return actorId;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getBeforeJson() {
        return beforeJson;
    }

    public String getAfterJson() {
        return afterJson;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getLastError() {
        return lastError;
    }
}
