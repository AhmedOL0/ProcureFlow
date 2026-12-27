package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.identity.application.RoleProvisioningService;
import com.procureflow.organization.application.TenantService;
import com.procureflow.organization.domain.Tenant;
import com.procureflow.organization.infrastructure.TenantRepository;
import com.procureflow.shared.web.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

/** Tenant lifecycle branches: strict creation, slug resolution, rename. */
class TenantServiceTest {

    private static final String SLUG = "acme";
    private static final UUID TENANT_ID = UUID.randomUUID();

    private TenantRepository tenants;
    private RoleProvisioningService roles;
    private TenantService service;

    @BeforeEach
    void setUp() {
        tenants = mock(TenantRepository.class);
        roles = mock(RoleProvisioningService.class);
        service = new TenantService(tenants, roles);
    }

    @Test
    void ensureTenantRejectsTakenSlugWithoutSaving() {
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.of(tenant()));

        assertApiError(() -> service.ensureTenant(SLUG, "Acme"), HttpStatus.CONFLICT, "TENANT_EXISTS");
        verify(tenants, never()).saveAndFlush(any());
        verify(roles, never()).ensureDefaultRoles(any());
    }

    @Test
    void ensureTenantCreatesAndProvisionsDefaultRoles() {
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.empty());
        when(tenants.saveAndFlush(any(Tenant.class))).thenAnswer(invocation -> {
            Tenant created = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(created, "id", TENANT_ID);
            return created;
        });

        UUID id = service.ensureTenant(SLUG, "Acme Inc");

        assertEquals(TENANT_ID, id);
        ArgumentCaptor<Tenant> captor = ArgumentCaptor.forClass(Tenant.class);
        verify(tenants).saveAndFlush(captor.capture());
        assertEquals(SLUG, captor.getValue().getSlug());
        assertEquals("Acme Inc", captor.getValue().getName());
        verify(roles).ensureDefaultRoles(TENANT_ID);
    }

    @Test
    void ensureTenantMapsConcurrentSlugRaceToConflict() {
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.empty());
        when(tenants.saveAndFlush(any(Tenant.class))).thenThrow(new DataIntegrityViolationException("duplicate slug"));

        assertApiError(() -> service.ensureTenant(SLUG, "Acme"), HttpStatus.CONFLICT, "TENANT_EXISTS");
        verify(roles, never()).ensureDefaultRoles(any());
    }

    @Test
    void requireTenantIdAnswersNotFoundForUnknownSlug() {
        when(tenants.findBySlug("nope")).thenReturn(Optional.empty());

        assertApiError(() -> service.requireTenantId("nope"), HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND");
    }

    @Test
    void requireTenantIdReturnsIdForKnownSlug() {
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.of(tenant()));

        assertEquals(TENANT_ID, service.requireTenantId(SLUG));
    }

    @Test
    void existsDelegatesToRepository() {
        when(tenants.existsBySlug(SLUG)).thenReturn(true);
        when(tenants.existsBySlug("nope")).thenReturn(false);

        assertTrue(service.exists(SLUG));
        assertFalse(service.exists("nope"));
    }

    @Test
    void currentRejectsunknownSlug() {
        when(tenants.findBySlug("nope")).thenReturn(Optional.empty());

        assertApiError(() -> service.current("nope"), HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND");
    }

    @Test
    void renameUpdatesNameAndSaves() {
        Tenant tenant = tenant();
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.of(tenant));
        when(tenants.save(any(Tenant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Tenant renamed = service.rename(SLUG, "Acme Renamed");

        assertEquals("Acme Renamed", renamed.getName());
        verify(tenants).save(tenant);
    }

    private static Tenant tenant() {
        Tenant tenant = new Tenant("Acme", SLUG);
        org.springframework.test.util.ReflectionTestUtils.setField(tenant, "id", TENANT_ID);
        return tenant;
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
