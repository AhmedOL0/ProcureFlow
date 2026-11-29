package com.procureflow.purchaseorder.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

/**
 * One logical goods receipt. The client reference is unique per tenant, so a
 * retried POST with the same reference replays instead of incrementing the
 * received quantities twice.
 */
@Entity
@Table(
        name = "order_receipts",
        uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id", "client_reference"}))
public class OrderReceipt {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "order_id", nullable = false)
    private UUID orderId;

    @Column(name = "client_reference", nullable = false, length = 100)
    private String clientReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderReceipt() {
        // JPA only
    }

    public OrderReceipt(UUID tenantId, UUID orderId, String clientReference) {
        this.tenantId = tenantId;
        this.orderId = orderId;
        this.clientReference = clientReference;
    }

    @PrePersist
    void onCreate() {
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public String getClientReference() {
        return clientReference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
