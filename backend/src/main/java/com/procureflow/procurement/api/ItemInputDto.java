package com.procureflow.procurement.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record ItemInputDto(
        @NotBlank @Size(max = 500) String description,
        @Size(max = 200) String category,
        @NotNull @Min(1) @Max(100_000) Integer quantity,
        @NotNull @Min(0) @Max(9_000_000_000_000L) Long unitPriceMinor,
        @Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a 3-letter ISO code") String currency,
        UUID supplierId) {
}
