package com.procureflow.supplier.api;

import java.util.List;
import java.util.UUID;

/** One batched directory-row payload: contact, categories and the on-time average. */
public record SupplierSummaryResponse(
        UUID id,
        ContactResponse primaryContact,
        List<CategoryResponse> categories,
        Double averageOnTime) {
}
