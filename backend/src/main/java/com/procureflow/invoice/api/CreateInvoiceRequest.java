package com.procureflow.invoice.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/** Book an invoice against a sent order's lines. */
public record CreateInvoiceRequest(
        @NotNull UUID orderId,
        @NotBlank @Size(max = 50) String number,
        @NotEmpty @Size(max = 200) List<@Valid InvoiceLineInput> lines) {

    public record InvoiceLineInput(
            @NotNull UUID orderItemId,
            @Min(1) @Max(1_000_000) int quantity) {
    }
}
