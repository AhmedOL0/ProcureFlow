package com.procureflow.approval.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Create an approval lane matching request totals in [{@code minAmountMinor}, {@code maxAmountMinor}). */
public record CreateWorkflowRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull @Min(0) @Max(9_000_000_000_000L) Long minAmountMinor,
        @Min(1) @Max(9_000_000_000_000L) Long maxAmountMinor,
        @Min(1) @Max(365) Integer escalateAfterDays) {
}
