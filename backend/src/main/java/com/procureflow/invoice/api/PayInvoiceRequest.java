package com.procureflow.invoice.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Record a payment against an invoice; overpaying is rejected. The client
 * reference makes a retried payment a replay instead of a double charge.
 */
public record PayInvoiceRequest(
        @Min(1) long amountMinor,
        @NotBlank @Size(max = 100) String clientReference) {
}
