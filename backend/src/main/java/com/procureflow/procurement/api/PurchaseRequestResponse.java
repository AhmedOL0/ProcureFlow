package com.procureflow.procurement.api;

import com.procureflow.procurement.domain.PurchaseRequest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PurchaseRequestResponse(
        UUID id,
        String tenantSlug,
        String title,
        String description,
        String priority,
        String status,
        UUID requesterId,
        List<ItemResponse> items,
        long totalMinor,
        String currency,
        Instant submittedAt,
        Instant createdAt) {

    public static PurchaseRequestResponse from(PurchaseRequest request, List<ItemResponse> items) {
        long total = items.stream().mapToLong(ItemResponse::lineTotalMinor).sum();
        // The request table stores no currency: the single-currency rule
        // means the first line's code is the request code. An empty draft
        // has no lines yet, so it answers the same MAD default the export
        // and document paths already use.
        String currency = items.isEmpty() || items.get(0).currency() == null
                ? "MAD"
                : items.get(0).currency();
        return new PurchaseRequestResponse(
                request.getId(),
                request.getTenant().getSlug(),
                request.getTitle(),
                request.getDescription(),
                request.getPriority().name(),
                request.getStatus().name(),
                request.getRequester().getId(),
                items,
                total,
                currency,
                request.getSubmittedAt(),
                request.getCreatedAt());
    }
}
