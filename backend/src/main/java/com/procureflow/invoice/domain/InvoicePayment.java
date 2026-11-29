package com.procureflow.invoice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

/**
 * One payment against an invoice. Immutable: refunds are a later epic. The
 * client reference is unique per tenant, so a retried payment replays.
 */
@Entity
@Table(
        name = "invoice_payments",
        uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id", "client_reference"}))
public class InvoicePayment {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false)
    private Invoice invoice;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(name = "client_reference", length = 100)
    private String clientReference;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected InvoicePayment() {
        // JPA only
    }

    public InvoicePayment(Invoice invoice, long amountMinor, String clientReference) {
        this.tenantId = invoice.getTenantId();
        this.invoice = invoice;
        this.amountMinor = amountMinor;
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

    public Invoice getInvoice() {
        return invoice;
    }

    public long getAmountMinor() {
        return amountMinor;
    }

    public String getClientReference() {
        return clientReference;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
