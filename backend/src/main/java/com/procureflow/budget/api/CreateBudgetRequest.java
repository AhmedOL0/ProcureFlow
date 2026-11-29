package com.procureflow.budget.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Open a named spending pot for one UTC month ({@code YYYY-MM}). */
public record CreateBudgetRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull @Pattern(regexp = "\\d{4}-\\d{2}", message = "Period must be YYYY-MM") String period,
        @NotNull @Min(0) @Max(9_000_000_000_000L) Long amountMinor,
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a 3-letter ISO code") String currency) {
}
