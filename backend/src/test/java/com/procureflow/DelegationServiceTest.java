package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.approval.application.DelegationService;
import com.procureflow.approval.domain.ApprovalDelegation;
import com.procureflow.approval.infrastructure.ApprovalDelegationRepository;
import com.procureflow.identity.application.PermissionCodes;
import com.procureflow.identity.application.UserLookup;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.shared.web.ApiException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Branch rules for decide-power delegation: who may grant, bounds, revocation. */
class DelegationServiceTest {

    private static final String SLUG = "acme";
    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID DELEGATOR = UUID.randomUUID();
    private static final UUID DELEGATE = UUID.randomUUID();
    private static final UUID DELEGATION_ID = UUID.randomUUID();

    private ApprovalDelegationRepository delegations;
    private UserLookup users;
    private DelegationService service;

    @BeforeEach
    void setUp() {
        delegations = mock(ApprovalDelegationRepository.class);
        users = mock(UserLookup.class);
        TenantProvisioning tenants = mock(TenantProvisioning.class);
        when(tenants.requireTenantId(SLUG)).thenReturn(TENANT_ID);
        service = new DelegationService(delegations, tenants, users);
    }

    @Test
    void createRequiresApproverPermission() {
        when(users.hasPermission(DELEGATOR, SLUG, PermissionCodes.PROCUREMENT_APPROVE))
                .thenReturn(false);

        assertApiError(
                () -> service.create(SLUG, DELEGATOR, DELEGATE, Instant.now().plusSeconds(3600)),
                HttpStatus.FORBIDDEN,
                "NOT_APPROVER");
        verify(delegations, never()).save(any());
    }

    @Test
    void createRejectsSelfDelegationAndPastEnd() {
        when(users.hasPermission(DELEGATOR, SLUG, PermissionCodes.PROCUREMENT_APPROVE))
                .thenReturn(true);

        assertApiError(
                () -> service.create(SLUG, DELEGATOR, DELEGATOR, Instant.now().plusSeconds(3600)),
                HttpStatus.BAD_REQUEST,
                "SELF_DELEGATION");
        assertApiError(
                () -> service.create(SLUG, DELEGATOR, DELEGATE, Instant.now().minusSeconds(1)),
                HttpStatus.BAD_REQUEST,
                "INVALID_PERIOD");
        assertApiError(() -> service.create(SLUG, DELEGATOR, DELEGATE, null), HttpStatus.BAD_REQUEST, "INVALID_PERIOD");
    }

    @Test
    void createRejectsForeignDelegate() {
        when(users.hasPermission(DELEGATOR, SLUG, PermissionCodes.PROCUREMENT_APPROVE))
                .thenReturn(true);
        when(users.existsInTenant(DELEGATE, SLUG)).thenReturn(false);

        assertApiError(
                () -> service.create(SLUG, DELEGATOR, DELEGATE, Instant.now().plusSeconds(3600)),
                HttpStatus.NOT_FOUND,
                "USER_NOT_FOUND");
    }

    @Test
    void createRejectsWhenWorkspaceLimitReached() {
        when(users.hasPermission(DELEGATOR, SLUG, PermissionCodes.PROCUREMENT_APPROVE))
                .thenReturn(true);
        when(users.existsInTenant(DELEGATE, SLUG)).thenReturn(true);
        when(delegations.countByTenantIdAndEndsAtAfter(any(), any())).thenReturn(100L);

        assertApiError(
                () -> service.create(SLUG, DELEGATOR, DELEGATE, Instant.now().plusSeconds(3600)),
                HttpStatus.CONFLICT,
                "DELEGATION_LIMIT_REACHED");
        verify(delegations, never()).save(any());
    }

    @Test
    void createSavesWhenUnderLimit() {
        when(users.hasPermission(DELEGATOR, SLUG, PermissionCodes.PROCUREMENT_APPROVE))
                .thenReturn(true);
        when(users.existsInTenant(DELEGATE, SLUG)).thenReturn(true);
        when(delegations.countByTenantIdAndEndsAtAfter(any(), any())).thenReturn(3L);
        when(delegations.save(any(ApprovalDelegation.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApprovalDelegation created =
                service.create(SLUG, DELEGATOR, DELEGATE, Instant.now().plusSeconds(3600));

        assertEquals(DELEGATOR, created.getDelegatorId());
        assertEquals(DELEGATE, created.getDelegateId());
        verify(delegations).deleteExpired(any(), any());
    }

    @Test
    void listReturnsTenantDelegations() {
        when(delegations.findTop200ByTenantIdOrderByCreatedAtDesc(TENANT_ID)).thenReturn(List.of(delegation()));

        assertEquals(1, service.list(SLUG).size());
    }

    @Test
    void revokeRejectsNonDelegatorNonAdmin() {
        when(delegations.findByIdAndTenantId(DELEGATION_ID, TENANT_ID)).thenReturn(Optional.of(delegation()));

        assertApiError(
                () -> service.revoke(SLUG, DELEGATION_ID, UUID.randomUUID(), false),
                HttpStatus.FORBIDDEN,
                "NOT_DELEGATOR");
        verify(delegations, never()).delete(any());
    }

    @Test
    void revokeAllowsDelegatorAndAdmin() {
        ApprovalDelegation delegation = delegation();
        when(delegations.findByIdAndTenantId(DELEGATION_ID, TENANT_ID)).thenReturn(Optional.of(delegation));

        service.revoke(SLUG, DELEGATION_ID, DELEGATOR, false);
        service.revoke(SLUG, DELEGATION_ID, UUID.randomUUID(), true);
        verify(delegations, org.mockito.Mockito.times(2)).delete(delegation);
    }

    @Test
    void revokeRejectsUnknownDelegation() {
        when(delegations.findByIdAndTenantId(DELEGATION_ID, TENANT_ID)).thenReturn(Optional.empty());

        assertApiError(
                () -> service.revoke(SLUG, DELEGATION_ID, DELEGATOR, true),
                HttpStatus.NOT_FOUND,
                "DELEGATION_NOT_FOUND");
    }

    private static ApprovalDelegation delegation() {
        ApprovalDelegation delegation = new ApprovalDelegation(
                TENANT_ID, DELEGATOR, DELEGATE, Instant.now().plusSeconds(3600));
        org.springframework.test.util.ReflectionTestUtils.setField(delegation, "id", DELEGATION_ID);
        return delegation;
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
