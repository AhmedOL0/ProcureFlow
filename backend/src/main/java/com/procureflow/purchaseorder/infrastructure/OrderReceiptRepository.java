package com.procureflow.purchaseorder.infrastructure;

import com.procureflow.purchaseorder.domain.OrderReceipt;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence adapter for goods-receipt idempotency records. */
public interface OrderReceiptRepository extends JpaRepository<OrderReceipt, UUID> {

    Optional<OrderReceipt> findByTenantIdAndClientReference(UUID tenantId, String clientReference);
}
