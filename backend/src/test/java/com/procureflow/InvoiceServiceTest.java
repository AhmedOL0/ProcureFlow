package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.audit.application.AuditTrailLogged;
import com.procureflow.invoice.application.InvoiceService;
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
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Branch rules for invoice booking and payment that the integration suite
 * covers only end to end: validation order, duplicate-line aggregation,
 * over-invoice and overflow guards, match views and payment replay.
 */
class InvoiceServiceTest {

    private static final String SLUG = "acme";
    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final UUID ITEM_ID = UUID.randomUUID();
    private static final UUID INVOICE_ID = UUID.randomUUID();

    private InvoiceRepository invoices;
    private InvoiceLineRepository lines;
    private InvoicePaymentRepository payments;
    private InvoiceOrderPort orders;
    private ApplicationEventPublisher events;
    private SimpleMeterRegistry meters;
    private InvoiceService service;

    @BeforeEach
    void setUp() {
        invoices = mock(InvoiceRepository.class);
        lines = mock(InvoiceLineRepository.class);
        payments = mock(InvoicePaymentRepository.class);
        orders = mock(InvoiceOrderPort.class);
        events = mock(ApplicationEventPublisher.class);
        meters = new SimpleMeterRegistry();
        TenantProvisioning tenants = mock(TenantProvisioning.class);
        when(tenants.requireTenantId(SLUG)).thenReturn(TENANT_ID);
        when(lines.sumQuantityByTenantAndOrderItems(eq(TENANT_ID), anyCollection()))
                .thenReturn(List.of());
        when(invoices.saveAndFlush(any(Invoice.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new InvoiceService(invoices, lines, payments, orders, tenants, events, meters);
    }

    private static InvoiceOrderPort.Line orderLine(int quantity, long unitPriceMinor) {
        return new InvoiceOrderPort.Line(ITEM_ID, "Widget", quantity, unitPriceMinor, "MAD", 0);
    }

    private static InvoiceOrderPort.LockedOrder lockedOrder(String status, InvoiceOrderPort.Line... orderLines) {
        return new InvoiceOrderPort.LockedOrder(ORDER_ID, UUID.randomUUID(), status, "MAD", List.of(orderLines));
    }

    @Test
    void createRejectsBlankNumberAndEmptyLines() {
        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "  ", List.of(line(1))),
                HttpStatus.BAD_REQUEST,
                "NUMBER_REQUIRED");
        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, null, List.of(line(1))),
                HttpStatus.BAD_REQUEST,
                "NUMBER_REQUIRED");
        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", null),
                HttpStatus.BAD_REQUEST,
                "EMPTY_INVOICE");
        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of()),
                HttpStatus.BAD_REQUEST,
                "EMPTY_INVOICE");
        verify(orders, never()).lockForInvoicing(any(), any());
    }

    @Test
    void createRejectsNonInvoicableOrderStatus() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("DRAFT", orderLine(10, 500)));

        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(1))),
                HttpStatus.CONFLICT,
                "ORDER_NOT_INVOICABLE");
        verify(invoices, never()).saveAndFlush(any());
    }

    @Test
    void createAcceptsReceivedAndPartiallyReceivedStatuses() {
        InvoiceOrderPort.Line item = orderLine(10, 500);
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("PARTIALLY_RECEIVED", item));
        assertEquals(
                "INV-1",
                service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(1)))
                        .getNumber());

        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("RECEIVED", item));
        assertEquals(
                "INV-2",
                service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-2", List.of(line(1)))
                        .getNumber());
    }

    @Test
    void createRejectsDuplicateNumberBeforeBooking() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));
        when(invoices.existsByTenantIdAndNumber(TENANT_ID, "INV-1")).thenReturn(true);

        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, " INV-1 ", List.of(line(1))),
                HttpStatus.CONFLICT,
                "DUPLICATE_NUMBER");
        verify(lines, never()).save(any(InvoiceLine.class));
    }

    @Test
    void createRejectsNonPositiveQuantityAndUnknownOrderItem() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));

        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(0))),
                HttpStatus.BAD_REQUEST,
                "INVALID_QTY");
        assertApiError(
                () -> service.create(
                        SLUG,
                        UUID.randomUUID(),
                        ORDER_ID,
                        "INV-1",
                        List.of(new InvoiceService.LineInput(UUID.randomUUID(), 1))),
                HttpStatus.NOT_FOUND,
                "ORDER_ITEM_NOT_FOUND");
    }

    @Test
    void createRejectsOverInvoiceAgainstOrderedQuantity() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));
        when(lines.sumQuantityByTenantAndOrderItems(eq(TENANT_ID), anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[] {ITEM_ID, 8L}));

        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(3))),
                HttpStatus.CONFLICT,
                "OVER_INVOICED");
    }

    @Test
    void createRejectsWhenDuplicateFragmentsExceedOrderedQuantity() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));

        // Each fragment alone fits the ordered quantity of 10; their sum does not.
        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(6), line(6))),
                HttpStatus.CONFLICT,
                "OVER_INVOICED");
    }

    @Test
    void createRejectsLineTotalOverflow() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID))
                .thenReturn(lockedOrder("SENT", orderLine(10, Long.MAX_VALUE / 2)));

        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(3))),
                HttpStatus.BAD_REQUEST,
                "AMOUNT_OVERFLOW");
    }

    @Test
    void createAggregatesDuplicateLinesAndTotals() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));

        Invoice created = service.create(SLUG, UUID.randomUUID(), ORDER_ID, " INV-9 ", List.of(line(2), line(3)));

        assertEquals("INV-9", created.getNumber());
        assertEquals(2500, created.getTotalMinor());
        ArgumentCaptor<InvoiceLine> lineCaptor = ArgumentCaptor.forClass(InvoiceLine.class);
        verify(lines, times(1)).save(lineCaptor.capture());
        assertEquals(ITEM_ID, lineCaptor.getValue().getOrderItemId());
        assertEquals(5, lineCaptor.getValue().getQuantity());
        verify(events).publishEvent(any(AuditTrailLogged.class));
        assertEquals(1.0, meters.find("procureflow.invoices").counter().count());
    }

    @Test
    void createMapsUniqueViolationToDuplicateNumber() {
        when(orders.lockForInvoicing(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));
        when(invoices.saveAndFlush(any(Invoice.class))).thenThrow(new DataIntegrityViolationException("duplicate key"));

        assertApiError(
                () -> service.create(SLUG, UUID.randomUUID(), ORDER_ID, "INV-1", List.of(line(1))),
                HttpStatus.CONFLICT,
                "DUPLICATE_NUMBER");
    }

    @Test
    void pageBranchesOnStatusAndNormalizesBlankQuery() {
        when(invoices.findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(invoices.findAllByTenantIdAndStatusAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(Invoice.Status.UNPAID), eq("INV"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        Paged<Invoice> all = service.page(SLUG, null, "  ", 0, 20);
        Paged<Invoice> unpaid = service.page(SLUG, Invoice.Status.UNPAID, "INV", 0, 20);

        assertEquals(0, all.totalElements());
        assertEquals(0, unpaid.totalElements());
        verify(invoices)
                .findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(""), any(Pageable.class));
        verify(invoices)
                .findAllByTenantIdAndStatusAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(Invoice.Status.UNPAID), eq("INV"), any(Pageable.class));
    }

    @Test
    void pageWithMatchShortCircuitsEmptyPage() {
        when(invoices.findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), Pageable.ofSize(20), 0));

        Paged<InvoiceService.MatchView> page = service.pageWithMatch(SLUG, null, null, 0, 20);

        assertEquals(0, page.content().size());
        verify(orders, never()).orderViews(any(), any());
        verify(lines, never()).quantitiesByInvoiceIds(any());
        verify(payments, never()).sumPaidByInvoiceIds(any());
    }

    @Test
    void pageWithMatchMapsInvoicedQuantitiesAndPaidTotals() {
        Invoice invoice = invoiceWithId(1000);
        InvoiceOrderPort.Line item = orderLine(10, 500);
        when(invoices.findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));
        when(orders.orderViews(eq(SLUG), any())).thenReturn(java.util.Map.of(ORDER_ID, lockedOrder("SENT", item)));
        when(lines.quantitiesByInvoiceIds(any())).thenReturn(List.<Object[]>of(new Object[] {INVOICE_ID, ITEM_ID, 4}));
        when(payments.sumPaidByInvoiceIds(any())).thenReturn(List.<Object[]>of(new Object[] {INVOICE_ID, 700L}));

        Paged<InvoiceService.MatchView> page = service.pageWithMatch(SLUG, null, "", 0, 20);

        InvoiceService.MatchView view = page.content().get(0);
        assertEquals(700, view.paidMinor());
        assertEquals(1, view.lines().size());
        assertEquals(4, view.lines().get(0).invoicedQty());
        assertEquals(10, view.lines().get(0).orderedQty());
    }

    @Test
    void pageWithMatchLeavesLinesEmptyWhenOrderViewMissing() {
        Invoice invoice = invoiceWithId(1000);
        when(invoices.findAllByTenantIdAndNumberContainingIgnoreCaseOrderByCreatedAtDesc(
                        eq(TENANT_ID), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(invoice)));
        when(orders.orderViews(eq(SLUG), any())).thenReturn(java.util.Map.of());
        when(lines.quantitiesByInvoiceIds(any())).thenReturn(List.of());
        when(payments.sumPaidByInvoiceIds(any())).thenReturn(List.of());

        InvoiceService.MatchView view =
                service.pageWithMatch(SLUG, null, null, 0, 20).content().get(0);

        assertEquals(0, view.lines().size());
        assertEquals(0, view.paidMinor());
    }

    @Test
    void matchSumsDuplicateLinesPerOrderItem() {
        Invoice invoice = invoiceWithId(2500);
        when(invoices.findByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.of(invoice));
        when(orders.orderView(SLUG, ORDER_ID)).thenReturn(lockedOrder("SENT", orderLine(10, 500)));
        when(lines.findAllByInvoice_IdOrderByCreatedAt(INVOICE_ID))
                .thenReturn(List.of(
                        new InvoiceLine(invoice, ITEM_ID, 2, 500, "MAD"),
                        new InvoiceLine(invoice, ITEM_ID, 3, 500, "MAD")));
        when(payments.sumPaidByInvoiceId(INVOICE_ID)).thenReturn(250L);

        InvoiceService.MatchView view = service.match(SLUG, INVOICE_ID);

        assertEquals(250, view.paidMinor());
        assertEquals(5, view.lines().get(0).invoicedQty());
    }

    @Test
    void getThrowsInvoiceNotFound() {
        when(invoices.findByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.empty());

        assertApiError(() -> service.get(SLUG, INVOICE_ID), HttpStatus.NOT_FOUND, "INVOICE_NOT_FOUND");
    }

    @Test
    void payRejectsInvalidAmountAndReference() {
        assertApiError(
                () -> service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 0, "ref-1"),
                HttpStatus.BAD_REQUEST,
                "INVALID_AMOUNT");
        assertApiError(
                () -> service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 100, "  "),
                HttpStatus.BAD_REQUEST,
                "INVALID_CLIENT_REFERENCE");
        assertApiError(
                () -> service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 100, "x".repeat(101)),
                HttpStatus.BAD_REQUEST,
                "INVALID_CLIENT_REFERENCE");
        verify(invoices, never()).lockByIdAndTenantId(any(), any());
    }

    @Test
    void payReplaysSameInvoiceWithoutSavingAgain() {
        Invoice invoice = invoiceWithId(1000);
        when(invoices.lockByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.of(invoice));
        when(payments.findByTenantIdAndClientReference(TENANT_ID, "ref-1"))
                .thenReturn(Optional.of(new InvoicePayment(invoice, 400, "ref-1")));

        Invoice result = service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 400, " ref-1 ");

        assertSame(invoice, result);
        verify(payments, never()).save(any());
        verify(invoices, never()).save(any());
    }

    @Test
    void payRejectsReferenceUsedForAnotherInvoice() {
        Invoice invoice = invoiceWithId(1000);
        Invoice other = new Invoice(TENANT_ID, ORDER_ID, "INV-2", 500, "MAD");
        ReflectionTestUtils.setField(other, "id", UUID.randomUUID());
        when(invoices.lockByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.of(invoice));
        when(payments.findByTenantIdAndClientReference(TENANT_ID, "ref-1"))
                .thenReturn(Optional.of(new InvoicePayment(other, 400, "ref-1")));

        assertApiError(
                () -> service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 400, "ref-1"),
                HttpStatus.CONFLICT,
                "DUPLICATE_PAYMENT_REFERENCE");
        verify(payments, never()).save(any());
    }

    @Test
    void payRejectsOverpayment() {
        Invoice invoice = invoiceWithId(1000);
        when(invoices.lockByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.of(invoice));
        when(payments.findByTenantIdAndClientReference(TENANT_ID, "ref-2")).thenReturn(Optional.empty());
        when(payments.sumPaidByInvoiceId(INVOICE_ID)).thenReturn(900L);

        assertApiError(
                () -> service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 200, "ref-2"), HttpStatus.CONFLICT, "OVERPAID");
        verify(payments, never()).save(any());
    }

    @Test
    void payMovesInvoiceToPartialAndPublishesAudit() {
        Invoice invoice = invoiceWithId(1000);
        when(invoices.lockByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.of(invoice));
        when(payments.findByTenantIdAndClientReference(TENANT_ID, "ref-3")).thenReturn(Optional.empty());
        when(payments.sumPaidByInvoiceId(INVOICE_ID)).thenReturn(400L);

        Invoice paid = service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 300, "ref-3");

        assertEquals(Invoice.Status.PARTIAL, paid.getStatus());
        ArgumentCaptor<InvoicePayment> paymentCaptor = ArgumentCaptor.forClass(InvoicePayment.class);
        verify(payments).save(paymentCaptor.capture());
        assertEquals(300, paymentCaptor.getValue().getAmountMinor());
        assertEquals("ref-3", paymentCaptor.getValue().getClientReference());
        verify(events).publishEvent(any(AuditTrailLogged.class));
        assertEquals(1.0, meters.find("procureflow.invoice.payments").counter().count());
    }

    @Test
    void payMovesInvoiceToPaidWhenCoveringTotal() {
        Invoice invoice = invoiceWithId(1000);
        when(invoices.lockByIdAndTenantId(INVOICE_ID, TENANT_ID)).thenReturn(Optional.of(invoice));
        when(payments.findByTenantIdAndClientReference(TENANT_ID, "ref-4")).thenReturn(Optional.empty());
        when(payments.sumPaidByInvoiceId(INVOICE_ID)).thenReturn(400L);

        Invoice paid = service.pay(SLUG, UUID.randomUUID(), INVOICE_ID, 600, "ref-4");

        assertEquals(Invoice.Status.PAID, paid.getStatus());
    }

    private static InvoiceService.LineInput line(int quantity) {
        return new InvoiceService.LineInput(ITEM_ID, quantity);
    }

    private static Invoice invoiceWithId(long totalMinor) {
        Invoice invoice = new Invoice(TENANT_ID, ORDER_ID, "INV-1", totalMinor, "MAD");
        ReflectionTestUtils.setField(invoice, "id", INVOICE_ID);
        return invoice;
    }

    private static void assertApiError(Runnable action, HttpStatus status, String code) {
        try {
            action.run();
            fail("expected ApiException " + code);
        } catch (ApiException e) {
            assertEquals(status, e.getStatus());
            assertEquals(code, e.getCode());
        }
    }
}
