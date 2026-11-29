package com.procureflow.invoice.application;

import com.procureflow.invoice.domain.Invoice;
import com.procureflow.invoice.domain.InvoiceLine;
import com.procureflow.invoice.domain.InvoicePayment;
import com.procureflow.invoice.infrastructure.InvoiceLineRepository;
import com.procureflow.invoice.infrastructure.InvoicePaymentRepository;
import com.procureflow.invoice.infrastructure.InvoiceRepository;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.purchaseorder.application.InvoiceOrderPort;
import com.procureflow.shared.web.ApiException;
import com.procureflow.shared.web.Paged;
import com.procureflow.audit.application.AuditTrailLogged;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Supplier invoices with a 3-way-match-lite: cumulative invoiced quantity
 * per order line can never exceed the ordered quantity, and the order row
 * locks while lines book so concurrent invoices serialize. Payments
 * accumulate to PAID; overpaying is rejected.
 */
@Service
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final InvoiceLineRepository lines;
    private final InvoicePaymentRepository payments;
    private final InvoiceOrderPort orders;
    private final TenantProvisioning tenants;
    private final ApplicationEventPublisher events;
    private final MeterRegistry meters;

    public InvoiceService(
            InvoiceRepository invoices,
            InvoiceLineRepository lines,
            InvoicePaymentRepository payments,
            InvoiceOrderPort orders,
            TenantProvisioning tenants,
            ApplicationEventPublisher events,
            MeterRegistry meters) {
        this.invoices = invoices;
        this.lines = lines;
        this.payments = payments;
        this.orders = orders;
        this.tenants = tenants;
        this.events = events;
        this.meters = meters;
    }

    @Transactional
    public Invoice create(String tenantSlug, UUID actorId, UUID orderId, String number, List<LineInput> inputs) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        if (number == null || number.isBlank()) {
            throw ApiException.badRequest("NUMBER_REQUIRED", "Invoice number is required");
        }
        if (inputs == null || inputs.isEmpty()) {
            throw ApiException.badRequest("EMPTY_INVOICE", "At least one invoice line is required");
        }
        InvoiceOrderPort.LockedOrder order = orders.lockForInvoicing(tenantSlug, orderId);
        if (!"SENT".equals(order.status())
                && !"PARTIALLY_RECEIVED".equals(order.status())
                && !"RECEIVED".equals(order.status())) {
            throw ApiException.conflict("ORDER_NOT_INVOICABLE", "Only sent orders can be invoiced");
        }
        if (invoices.existsByTenantIdAndNumber(tenantId, number.trim())) {
            throw ApiException.conflict("DUPLICATE_NUMBER", "This invoice number already exists");
        }
        Map<UUID, InvoiceOrderPort.Line> orderLines = order.lines().stream()
                .collect(Collectors.toMap(InvoiceOrderPort.Line::id, Function.identity()));
        // Aggregate duplicate lines for the same order item before validating:
        // a client may send the same item twice, and the ordered quantity must
        // be checked against the sum, not each fragment. Insertion order is
        // preserved so the invoice line order mirrors the request.
        Map<UUID, Long> requested = new LinkedHashMap<>();
        for (LineInput input : inputs) {
            if (input.quantity() < 1) {
                throw ApiException.badRequest("INVALID_QTY", "Invoiced quantity must be positive");
            }
            requested.merge(input.orderItemId(), (long) input.quantity(), InvoiceService::addQuantity);
        }
        // One grouped sum for all input lines, not one query per line: same
        // snapshot (same locked transaction), identical over-invoice math.
        Map<UUID, Long> invoiced = new HashMap<>();
        for (Object[] row : lines.sumQuantityByTenantAndOrderItems(
                tenantId, requested.keySet().stream().toList())) {
            invoiced.put((UUID) row[0], (Long) row[1]);
        }
        long total = 0;
        for (Map.Entry<UUID, Long> entry : requested.entrySet()) {
            InvoiceOrderPort.Line orderLine = orderLines.get(entry.getKey());
            if (orderLine == null) {
                throw ApiException.notFound("ORDER_ITEM_NOT_FOUND", "Order line not found on this order");
            }
            long quantity = entry.getValue();
            long already = invoiced.getOrDefault(entry.getKey(), 0L);
            if (already + quantity > orderLine.quantity()) {
                throw ApiException.conflict("OVER_INVOICED", "Cannot invoice more than ordered");
            }
            total = addTotal(total, lineTotal(quantity, orderLine.unitPriceMinor()));
        }
        try {
            Invoice invoice = new Invoice(tenantId, orderId, number.trim(), total, order.currency());
            invoices.saveAndFlush(invoice);
            for (Map.Entry<UUID, Long> entry : requested.entrySet()) {
                InvoiceOrderPort.Line orderLine = orderLines.get(entry.getKey());
                lines.save(new InvoiceLine(
                        invoice,
                        entry.getKey(),
                        Math.toIntExact(entry.getValue()),
                        orderLine.unitPriceMinor(),
                        orderLine.currency()));
            }
            events.publishEvent(AuditTrailLogged.now(
                    tenantSlug, actorId, "INVOICE_CREATED", "invoice", invoice.getId(), null,
                    Map.of("number", invoice.getNumber(), "totalMinor", invoice.getTotalMinor(),
                            "status", "UNPAID")));
            meters.counter("procureflow.invoices").increment();
            return invoice;
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("DUPLICATE_NUMBER", "This invoice number already exists");
        }
    }

    @Transactional(readOnly = true)
    public Paged<Invoice> page(String tenantSlug, Invoice.Status status, String query, int page, int size) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        String terms = query == null || query.isBlank() ? "" : query;
        PageRequest pageable = PageRequest.of(page, size);
        Page<Invoice> found = status == null
                ? invoices.findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        tenantId, terms, pageable)
                : invoices.findAllByTenantIdAndStatusAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        tenantId, status, terms, pageable);
        return Paged.of(found.getContent(), page, size, found.getTotalElements());
    }

    /**
     * Paged invoices with their 3-way match and paid totals. Orders, invoice
     * lines and payments are each fetched once for the whole page; the old
     * path re-ran the full match per row (orders + lines + payments).
     */
    @Transactional(readOnly = true)
    public Paged<MatchView> pageWithMatch(
            String tenantSlug, Invoice.Status status, String query, int page, int size) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        String terms = query == null || query.isBlank() ? "" : query;
        PageRequest pageable = PageRequest.of(page, size);
        Page<Invoice> found = status == null
                ? invoices.findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        tenantId, terms, pageable)
                : invoices.findAllByTenantIdAndStatusAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        tenantId, status, terms, pageable);
        List<Invoice> content = found.getContent();
        if (content.isEmpty()) {
            return Paged.of(List.of(), page, size, found.getTotalElements());
        }
        List<UUID> invoiceIds = content.stream().map(Invoice::getId).toList();
        Set<UUID> orderIds = content.stream().map(Invoice::getOrderId).collect(Collectors.toSet());
        Map<UUID, InvoiceOrderPort.LockedOrder> orderViews = orders.orderViews(tenantSlug, orderIds);
        Map<UUID, Map<UUID, Long>> invoicedByInvoice = new HashMap<>();
        for (Object[] row : lines.quantitiesByInvoiceIds(invoiceIds)) {
            UUID invoiceId = (UUID) row[0];
            UUID orderItemId = (UUID) row[1];
            long quantity = ((Number) row[2]).longValue();
            invoicedByInvoice
                    .computeIfAbsent(invoiceId, id -> new HashMap<>())
                    .merge(orderItemId, quantity, Long::sum);
        }
        Map<UUID, Long> paidByInvoice = new HashMap<>();
        for (Object[] row : payments.sumPaidByInvoiceIds(invoiceIds)) {
            paidByInvoice.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        List<MatchView> views = content.stream()
                .map(invoice -> {
                    InvoiceOrderPort.LockedOrder order = orderViews.get(invoice.getOrderId());
                    Map<UUID, Long> invoiced =
                            invoicedByInvoice.getOrDefault(invoice.getId(), Map.of());
                    List<MatchLine> matchLines = order == null
                            ? List.of()
                            : order.lines().stream()
                                    .map(line -> new MatchLine(
                                            line.id(),
                                            line.quantity(),
                                            line.receivedQty(),
                                            invoiced.getOrDefault(line.id(), 0L)))
                                    .toList();
                    return new MatchView(
                            invoice, matchLines, paidByInvoice.getOrDefault(invoice.getId(), 0L));
                })
                .toList();
        return Paged.of(views, page, size, found.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Invoice get(String tenantSlug, UUID id) {
        return scoped(tenantSlug, id);
    }

    @Transactional(readOnly = true)
    public MatchView match(String tenantSlug, UUID id) {
        Invoice invoice = scoped(tenantSlug, id);
        InvoiceOrderPort.LockedOrder order = orders.orderView(tenantSlug, invoice.getOrderId());
        Map<UUID, Long> invoicedByLine = lines.findAllByInvoice_IdOrderByCreatedAt(id).stream()
                .collect(Collectors.toMap(
                        InvoiceLine::getOrderItemId, l -> (long) l.getQuantity(), Long::sum));
        List<MatchLine> matchLines = new ArrayList<>();
        for (InvoiceOrderPort.Line orderLine : order.lines()) {
            matchLines.add(new MatchLine(
                    orderLine.id(),
                    orderLine.quantity(),
                    orderLine.receivedQty(),
                    invoicedByLine.getOrDefault(orderLine.id(), 0L)));
        }
        long paid = payments.sumPaidByInvoiceId(id);
        return new MatchView(invoice, matchLines, paid);
    }

    @Transactional
    public Invoice pay(
            String tenantSlug, UUID actorId, UUID id, long amountMinor, String clientReference) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        if (amountMinor < 1) {
            throw ApiException.badRequest("INVALID_AMOUNT", "Payment amount must be positive");
        }
        String reference = clientReference == null ? "" : clientReference.trim();
        if (reference.isEmpty() || reference.length() > 100) {
            throw ApiException.badRequest(
                    "INVALID_CLIENT_REFERENCE", "A client reference of at most 100 characters is required");
        }
        Invoice invoice = invoices
                .lockByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> ApiException.notFound("INVOICE_NOT_FOUND", "Invoice not found"));
        var replay = payments.findByTenantIdAndClientReference(tenantId, reference);
        if (replay.isPresent()) {
            if (!replay.get().getInvoice().getId().equals(id)) {
                throw ApiException.conflict(
                        "DUPLICATE_PAYMENT_REFERENCE",
                        "This client reference was already used for another invoice");
            }
            return invoice;
        }
        long paid = payments.sumPaidByInvoiceId(id);
        if (paid + amountMinor > invoice.getTotalMinor()) {
            throw ApiException.conflict("OVERPAID", "Payment exceeds the invoice total");
        }
        String before = invoice.getStatus().name();
        payments.save(new InvoicePayment(invoice, amountMinor, reference));
        invoice.applyPayments(paid + amountMinor);
        invoices.save(invoice);
        meters.counter("procureflow.invoice.payments").increment();
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "INVOICE_PAID", "invoice", invoice.getId(),
                Map.of("status", before, "paidMinor", paid),
                Map.of("status", invoice.getStatus().name(), "paidMinor", paid + amountMinor,
                        "clientReference", reference)));
        return invoice;
    }

    private Invoice scoped(String tenantSlug, UUID id) {
        return invoices
                .findByIdAndTenantId(id, tenants.requireTenantId(tenantSlug))
                .orElseThrow(() -> ApiException.notFound("INVOICE_NOT_FOUND", "Invoice not found"));
    }

    private static long addQuantity(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException e) {
            throw ApiException.badRequest("INVALID_QTY", "Invoiced quantity is too large");
        }
    }

    private static long lineTotal(long quantity, long unitPriceMinor) {
        try {
            return Math.multiplyExact(quantity, unitPriceMinor);
        } catch (ArithmeticException e) {
            throw ApiException.badRequest("AMOUNT_OVERFLOW", "Invoice total is too large");
        }
    }

    private static long addTotal(long left, long right) {
        try {
            return Math.addExact(left, right);
        } catch (ArithmeticException e) {
            throw ApiException.badRequest("AMOUNT_OVERFLOW", "Invoice total is too large");
        }
    }

    public record LineInput(UUID orderItemId, int quantity) {
    }

    public record MatchLine(UUID orderItemId, int orderedQty, int receivedQty, long invoicedQty) {
    }

    public record MatchView(Invoice invoice, List<MatchLine> lines, long paidMinor) {
    }
}
