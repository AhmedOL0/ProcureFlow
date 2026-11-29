package com.procureflow.purchaseorder.application;

import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.procurement.application.OrderSourcePort;
import com.procureflow.purchaseorder.domain.OrderItem;
import com.procureflow.purchaseorder.domain.OrderReceipt;
import com.procureflow.purchaseorder.domain.PurchaseOrder;
import com.procureflow.purchaseorder.infrastructure.OrderItemRepository;
import com.procureflow.purchaseorder.infrastructure.OrderReceiptRepository;
import com.procureflow.purchaseorder.infrastructure.PurchaseOrderRepository;
import com.procureflow.shared.web.ApiException;
import com.procureflow.shared.web.Paged;
import com.procureflow.supplier.application.SupplierLookup;
import com.procureflow.audit.application.AuditTrailLogged;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supplier orders born from approved requests. Creation snapshots the
 * request lines; sending flips the request to ORDERED in the same
 * transaction. Receipt accumulates per line and derives the status, so a
 * partial delivery reads PARTIALLY_RECEIVED until every line is full.
 */
@Service
public class OrderService {

    private final PurchaseOrderRepository orders;
    private final OrderItemRepository lines;
    private final OrderReceiptRepository receipts;
    private final OrderSourcePort requests;
    private final SupplierLookup suppliers;
    private final TenantProvisioning tenants;
    private final ApplicationEventPublisher events;

    public OrderService(
            PurchaseOrderRepository orders,
            OrderItemRepository lines,
            OrderReceiptRepository receipts,
            OrderSourcePort requests,
            SupplierLookup suppliers,
            TenantProvisioning tenants,
            ApplicationEventPublisher events) {
        this.orders = orders;
        this.lines = lines;
        this.receipts = receipts;
        this.requests = requests;
        this.suppliers = suppliers;
        this.tenants = tenants;
        this.events = events;
    }

    @Transactional
    public PurchaseOrder create(String tenantSlug, UUID actorId, UUID requestId, UUID supplierId) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        if (!suppliers.existsInTenant(supplierId, tenantSlug)) {
            throw ApiException.notFound("SUPPLIER_NOT_FOUND", "Supplier not found");
        }
        // Lock before reading the status: cancel locks the same request row,
        // so one side wins and the loser never creates an order on a
        // cancelled request.
        OrderSourcePort.Snapshot snapshot = requests.snapshotForUpdate(tenantSlug, requestId);
        if (!"APPROVED".equals(snapshot.status())) {
            throw ApiException.conflict("NOT_APPROVED", "Only approved requests become orders");
        }
        if (orders.existsByRequestIdAndStatusNot(requestId, PurchaseOrder.Status.CANCELLED)) {
            throw ApiException.conflict("ALREADY_ORDERED", "This request already has an active order");
        }
        try {
            PurchaseOrder order = new PurchaseOrder(tenantId, requestId, supplierId, snapshot.currency());
            orders.saveAndFlush(order);
            for (OrderSourcePort.Line line : snapshot.lines()) {
                lines.save(new OrderItem(
                        order,
                        line.description(),
                        line.category(),
                        line.quantity(),
                        line.unitPriceMinor(),
                        line.currency()));
            }
            events.publishEvent(AuditTrailLogged.now(
                    tenantSlug, actorId, "ORDER_CREATED", "purchase_order", order.getId(), null,
                    Map.of("status", "DRAFT", "supplierId", supplierId.toString())));
            return order;
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("ALREADY_ORDERED", "This request already has an order");
        }
    }

    @Transactional(readOnly = true)
    public Paged<PurchaseOrder> page(String tenantSlug, PurchaseOrder.Status status, int page, int size) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        PageRequest pageable = PageRequest.of(page, size);
        Page<PurchaseOrder> found = status == null
                ? orders.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable)
                : orders.findAllByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status, pageable);
        return Paged.of(found.getContent(), page, size, found.getTotalElements());
    }

    /**
     * Paged orders with their lines in one extra query for the whole page,
     * not one query per row. The controller maps these detached views after
     * the transaction closes (OSIV is off).
     */
    @Transactional(readOnly = true)
    public Paged<OrderWithLines> pageWithLines(
            String tenantSlug, PurchaseOrder.Status status, int page, int size) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        PageRequest pageable = PageRequest.of(page, size);
        Page<PurchaseOrder> found = status == null
                ? orders.findAllByTenantIdOrderByCreatedAtDesc(tenantId, pageable)
                : orders.findAllByTenantIdAndStatusOrderByCreatedAtDesc(tenantId, status, pageable);
        List<PurchaseOrder> content = found.getContent();
        Map<UUID, List<OrderItem>> byOrder = new HashMap<>();
        if (!content.isEmpty()) {
            for (OrderItem line : lines.findAllByOrder_IdInOrderByOrder_IdAscCreatedAtAsc(
                    content.stream().map(PurchaseOrder::getId).toList())) {
                byOrder.computeIfAbsent(line.getOrder().getId(), id -> new ArrayList<>()).add(line);
            }
        }
        return Paged.of(
                content.stream()
                        .map(order -> new OrderWithLines(order, byOrder.getOrDefault(order.getId(), List.of())))
                        .toList(),
                page,
                size,
                found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PurchaseOrder get(String tenantSlug, UUID id) {
        return scoped(tenantSlug, id);
    }

    @Transactional(readOnly = true)
    public List<OrderItem> lines(String tenantSlug, UUID id) {
        scoped(tenantSlug, id);
        return lines.findAllByOrder_IdOrderByCreatedAt(id);
    }

    /**
     * Line totals for a batch of orders in one query — exports sum without
     * the per-row enrichment the paged list endpoint performs.
     */
    @Transactional(readOnly = true)
    public Map<UUID, Long> totalsFor(List<UUID> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> totals = new HashMap<>();
        for (OrderItem line : lines.findAllByOrder_IdInOrderByOrder_IdAscCreatedAtAsc(orderIds)) {
            totals.merge(line.getOrder().getId(), line.lineTotalMinor(), Long::sum);
        }
        return totals;
    }

    @Transactional
    public PurchaseOrder send(String tenantSlug, UUID actorId, UUID id) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        PurchaseOrder order = orders
                .lockByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Purchase order not found"));
        if (order.getStatus() != PurchaseOrder.Status.DRAFT) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only draft orders can be sent");
        }
        order.setStatus(PurchaseOrder.Status.SENT);
        orders.save(order);
        requests.markOrdered(tenantSlug, order.getRequestId());
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "ORDER_SENT", "purchase_order", order.getId(),
                Map.of("status", "DRAFT"), Map.of("status", "SENT")));
        return order;
    }

    @Transactional
    public PurchaseOrder receive(
            String tenantSlug, UUID actorId, UUID id, String clientReference, List<Receipt> receiptLines) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        String reference = clientReference == null ? "" : clientReference.trim();
        if (reference.isEmpty() || reference.length() > 100) {
            throw ApiException.badRequest(
                    "INVALID_CLIENT_REFERENCE", "A client reference of at most 100 characters is required");
        }
        PurchaseOrder order = orders
                .lockByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Purchase order not found"));
        // A retry after a network failure carries the same reference. Return
        // the order untouched instead of receiving the same goods twice.
        var replay = receipts.findByTenantIdAndClientReference(tenantId, reference);
        if (replay.isPresent()) {
            if (!replay.get().getOrderId().equals(id)) {
                throw ApiException.conflict(
                        "DUPLICATE_RECEIPT_REFERENCE",
                        "This client reference was already used for another order");
            }
            return order;
        }
        String before = order.getStatus().name();
        if (order.getStatus() != PurchaseOrder.Status.SENT
                && order.getStatus() != PurchaseOrder.Status.PARTIALLY_RECEIVED) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only sent orders receive goods");
        }
        if (receiptLines == null || receiptLines.isEmpty()) {
            throw ApiException.badRequest("EMPTY_RECEIPT", "At least one received line is required");
        }
        // One fetch serves both the per-line checks and the fullness
        // derivation below — previously each receipt re-read its line and
        // the whole set was fetched a second time. Same locked transaction,
        // identical math.
        Map<UUID, OrderItem> byId = new HashMap<>();
        for (OrderItem line : lines.findAllByOrder_IdOrderByCreatedAt(order.getId())) {
            byId.put(line.getId(), line);
        }
        for (Receipt receipt : receiptLines) {
            OrderItem line = byId.get(receipt.itemId());
            if (line == null) {
                throw ApiException.notFound("ORDER_ITEM_NOT_FOUND", "Order line not found");
            }
            if (receipt.quantity() < 1) {
                throw ApiException.badRequest("INVALID_QTY", "Received quantity must be positive");
            }
            if (line.getReceivedQty() + receipt.quantity() > line.getQuantity()) {
                throw ApiException.conflict("OVER_RECEIPT", "Cannot receive more than ordered");
            }
            line.receive(receipt.quantity());
            lines.save(line);
        }
        boolean full = byId.values().stream().allMatch(OrderItem::isFullyReceived);
        order.setStatus(full ? PurchaseOrder.Status.RECEIVED : PurchaseOrder.Status.PARTIALLY_RECEIVED);
        orders.save(order);
        receipts.save(new OrderReceipt(tenantId, order.getId(), reference));
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "ORDER_RECEIVED", "purchase_order", order.getId(),
                Map.of("status", before),
                Map.of("status", order.getStatus().name(), "lines", receiptLines.size(),
                        "clientReference", reference)));
        return order;
    }

    @Transactional
    public PurchaseOrder close(String tenantSlug, UUID actorId, UUID id) {
        PurchaseOrder order = scopedForWrite(tenantSlug, id);
        if (order.getStatus() != PurchaseOrder.Status.RECEIVED) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only received orders can be closed");
        }
        order.setStatus(PurchaseOrder.Status.CLOSED);
        orders.save(order);
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "ORDER_CLOSED", "purchase_order", order.getId(),
                Map.of("status", "RECEIVED"), Map.of("status", "CLOSED")));
        return order;
    }

    @Transactional
    public PurchaseOrder cancel(String tenantSlug, UUID actorId, UUID id) {
        PurchaseOrder order = scopedForWrite(tenantSlug, id);
        if (order.getStatus() != PurchaseOrder.Status.DRAFT && order.getStatus() != PurchaseOrder.Status.SENT) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only draft or sent orders can be cancelled");
        }
        String before = order.getStatus().name();
        order.setStatus(PurchaseOrder.Status.CANCELLED);
        orders.save(order);
        Map<String, Object> after = new HashMap<>();
        after.put("status", "CANCELLED");
        if ("SENT".equals(before)) {
            // Sending flipped the request to ORDERED. Cancelling the order
            // must reopen it, otherwise the approved request is unorderable
            // (the unique link) and the budget reservation never resolves.
            requests.reopen(tenantSlug, order.getRequestId());
            after.put("requestStatus", "APPROVED");
        }
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "ORDER_CANCELLED", "purchase_order", order.getId(),
                Map.of("status", before), after));
        return order;
    }

    private PurchaseOrder scoped(String tenantSlug, UUID id) {
        return orders
                .findByIdAndTenantId(id, tenants.requireTenantId(tenantSlug))
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Purchase order not found"));
    }

    private PurchaseOrder scopedForWrite(String tenantSlug, UUID id) {
        return orders
                .lockByIdAndTenantId(id, tenants.requireTenantId(tenantSlug))
                .orElseThrow(() -> ApiException.notFound("ORDER_NOT_FOUND", "Purchase order not found"));
    }

    public record Receipt(UUID itemId, int quantity) {
    }

    public record OrderWithLines(PurchaseOrder order, List<OrderItem> lines) {
    }
}
