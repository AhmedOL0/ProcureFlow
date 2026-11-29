package com.procureflow.purchaseorder.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Record goods receipt: one or more order lines with received quantities and
 * a client reference that makes a retry a replay.
 */
public record ReceiveRequest(
        @NotBlank @Size(max = 100) String clientReference,
        @NotEmpty @Size(max = 200) List<@Valid ReceiptLine> lines) {

    public record ReceiptLine(
            @NotNull UUID itemId,
            @Min(1) @Max(1_000_000) int quantity) {
    }
}
