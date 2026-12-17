package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.shared.web.ApiException;
import com.procureflow.supplier.application.ContactService;
import com.procureflow.supplier.domain.Supplier;
import com.procureflow.supplier.domain.SupplierContact;
import com.procureflow.supplier.infrastructure.SupplierContactRepository;
import com.procureflow.supplier.infrastructure.SupplierRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

/** Unit rules for supplier contact scoping, partial updates and primary conflicts. */
class ContactServiceTest {

    private static final String SLUG = "acme";
    private static final UUID SUPPLIER_ID = UUID.randomUUID();
    private static final UUID CONTACT_ID = UUID.randomUUID();

    private SupplierContactRepository contacts;
    private SupplierRepository suppliers;
    private ContactService service;
    private Supplier supplier;

    @BeforeEach
    void setUp() {
        contacts = mock(SupplierContactRepository.class);
        suppliers = mock(SupplierRepository.class);
        supplier = mock(Supplier.class);
        when(supplier.getId()).thenReturn(SUPPLIER_ID);
        service = new ContactService(contacts, suppliers);
    }

    @Test
    void listReturnsContactsForScopedSupplier() {
        List<SupplierContact> rows = List.of(new SupplierContact(supplier, "Ada"));
        when(suppliers.findByIdAndTenantSlug(SUPPLIER_ID, SLUG)).thenReturn(Optional.of(supplier));
        when(contacts.findAllBySupplier(SUPPLIER_ID, SLUG)).thenReturn(rows);

        assertSame(rows, service.list(SLUG, SUPPLIER_ID));
    }

    @Test
    void listRejectsMissingSupplier() {
        when(suppliers.findByIdAndTenantSlug(SUPPLIER_ID, SLUG)).thenReturn(Optional.empty());

        assertApiError(() -> service.list(SLUG, SUPPLIER_ID), HttpStatus.NOT_FOUND, "SUPPLIER_NOT_FOUND");
    }

    @Test
    void addSetsFieldsAndUnsetsOtherPrimariesOnlyWhenPrimary() {
        when(suppliers.findByIdAndTenantSlug(SUPPLIER_ID, SLUG)).thenReturn(Optional.of(supplier));
        when(contacts.saveAndFlush(any(SupplierContact.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SupplierContact primary = service.add(SLUG, SUPPLIER_ID, "Ada", "ada@acme.test", "555", "Buyer", true);

        assertEquals("Ada", primary.getName());
        assertEquals("ada@acme.test", primary.getEmail());
        assertEquals("555", primary.getPhone());
        assertEquals("Buyer", primary.getTitle());
        assertTrue(primary.isPrimary());
        verify(contacts).unsetPrimaries(SUPPLIER_ID, null);

        SupplierContact secondary = service.add(SLUG, SUPPLIER_ID, "Grace", null, null, null, false);

        assertFalse(secondary.isPrimary());
        verify(contacts).unsetPrimaries(SUPPLIER_ID, null);
        verify(contacts, org.mockito.Mockito.times(1)).unsetPrimaries(SUPPLIER_ID, null);
    }

    @Test
    void updateOnlyChangesProvidedFields() {
        SupplierContact contact = new SupplierContact(supplier, "Ada");
        contact.setEmail("old@acme.test");
        when(contacts.findByIdAndTenantSlug(CONTACT_ID, SLUG)).thenReturn(Optional.of(contact));
        when(contacts.saveAndFlush(contact)).thenReturn(contact);

        SupplierContact updated = service.update(SLUG, CONTACT_ID, null, "new@acme.test", null, null, null);

        assertSame(contact, updated);
        assertEquals("Ada", updated.getName());
        assertEquals("new@acme.test", updated.getEmail());
        assertFalse(updated.isPrimary());
        verify(contacts, never()).unsetPrimaries(any(), any());
    }

    @Test
    void updatePrimaryUnsetsOthersAndDemotionDoesNot() {
        SupplierContact contact = new SupplierContact(supplier, "Ada");
        when(contacts.findByIdAndTenantSlug(CONTACT_ID, SLUG)).thenReturn(Optional.of(contact));
        when(contacts.saveAndFlush(contact)).thenReturn(contact);

        service.update(SLUG, CONTACT_ID, "Ada Lovelace", null, "555", "Buyer", true);
        assertTrue(contact.isPrimary());
        verify(contacts).unsetPrimaries(SUPPLIER_ID, null);

        service.update(SLUG, CONTACT_ID, null, null, null, null, false);
        assertFalse(contact.isPrimary());
        verify(contacts, org.mockito.Mockito.times(1)).unsetPrimaries(SUPPLIER_ID, null);
    }

    @Test
    void updateAndRemoveRejectUnknownContact() {
        when(contacts.findByIdAndTenantSlug(CONTACT_ID, SLUG)).thenReturn(Optional.empty());

        assertApiError(
                () -> service.update(SLUG, CONTACT_ID, "Ada", null, null, null, null),
                HttpStatus.NOT_FOUND,
                "CONTACT_NOT_FOUND");
        assertApiError(() -> service.remove(SLUG, CONTACT_ID), HttpStatus.NOT_FOUND, "CONTACT_NOT_FOUND");
    }

    @Test
    void removeDeletesScopedContact() {
        SupplierContact contact = new SupplierContact(supplier, "Ada");
        when(contacts.findByIdAndTenantSlug(CONTACT_ID, SLUG)).thenReturn(Optional.of(contact));

        service.remove(SLUG, CONTACT_ID);

        verify(contacts).delete(contact);
    }

    @Test
    void primaryRaceMapsConstraintViolationToConflict() {
        when(suppliers.findByIdAndTenantSlug(SUPPLIER_ID, SLUG)).thenReturn(Optional.of(supplier));
        when(contacts.saveAndFlush(any(SupplierContact.class)))
                .thenThrow(new DataIntegrityViolationException("uq_supplier_contacts_primary"));

        assertApiError(
                () -> service.add(SLUG, SUPPLIER_ID, "Ada", null, null, null, true),
                HttpStatus.CONFLICT,
                "PRIMARY_CONFLICT");
    }

    private static void assertApiError(Runnable action, HttpStatus status, String code) {
        try {
            action.run();
            fail("expected " + code);
        } catch (ApiException e) {
            assertEquals(status, e.getStatus());
            assertEquals(code, e.getCode());
        }
    }
}
