package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.procureflow.organization.application.DepartmentService;
import com.procureflow.organization.domain.Department;
import com.procureflow.organization.domain.Tenant;
import com.procureflow.organization.infrastructure.DepartmentRepository;
import com.procureflow.organization.infrastructure.MembershipRepository;
import com.procureflow.organization.infrastructure.TenantRepository;
import com.procureflow.shared.web.ApiException;
import com.procureflow.shared.web.Paged;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

/** Department branches: scoped CRUD, duplicate names, parent rules, delete guard. */
class DepartmentServiceTest {

    private static final String SLUG = "acme";
    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID DEPT_ID = UUID.randomUUID();
    private static final UUID PARENT_ID = UUID.randomUUID();
    private static final UUID ACTOR = UUID.randomUUID();

    private DepartmentRepository departments;
    private MembershipRepository memberships;
    private TenantRepository tenants;
    private ApplicationEventPublisher events;
    private DepartmentService service;

    @BeforeEach
    void setUp() {
        departments = mock(DepartmentRepository.class);
        memberships = mock(MembershipRepository.class);
        tenants = mock(TenantRepository.class);
        events = mock(ApplicationEventPublisher.class);
        service = new DepartmentService(departments, memberships, tenants, events);
    }

    @Test
    void pageNormalizesBlankQueryToEmptyString() {
        when(departments.findPageByTenantSlug(eq(SLUG), eq(""), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(departments.findPageByTenantSlug(eq(SLUG), eq("ops"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        Paged<Department> blank = service.page(SLUG, "  ", 0, 20);
        Paged<Department> named = service.page(SLUG, "ops", 0, 20);

        assertEquals(0, blank.totalElements());
        assertEquals(0, named.totalElements());
        verify(departments).findPageByTenantSlug(eq(SLUG), eq(""), any(Pageable.class));
    }

    @Test
    void memberCountsShortCircuitsEmptyIds() {
        assertTrue(service.memberCounts(SLUG, null).isEmpty());
        assertTrue(service.memberCounts(SLUG, List.of()).isEmpty());
        verify(memberships, never()).countByDepartmentIds(any());
    }

    @Test
    void memberCountsMapsGroupedRows() {
        when(memberships.countByDepartmentIds(List.of(DEPT_ID)))
                .thenReturn(List.<Object[]>of(new Object[] {DEPT_ID, 7}));

        Map<UUID, Long> counts = service.memberCounts(SLUG, List.of(DEPT_ID));

        assertEquals(7L, counts.get(DEPT_ID));
    }

    @Test
    void createRejectsDuplicateNameInTenant() {
        when(departments.existsByTenantSlugAndName(SLUG, "Ops")).thenReturn(true);

        assertApiError(() -> service.create(SLUG, ACTOR, "Ops", null), HttpStatus.CONFLICT, "DEPARTMENT_EXISTS");
        verify(departments, never()).save(any());
    }

    @Test
    void createRejectsUnknownTenant() {
        when(departments.existsByTenantSlugAndName(SLUG, "Ops")).thenReturn(false);
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.empty());

        assertApiError(() -> service.create(SLUG, ACTOR, "Ops", null), HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND");
    }

    @Test
    void createRejectsForeignParent() {
        stubTenant();
        when(departments.existsByTenantSlugAndName(SLUG, "Ops")).thenReturn(false);
        when(departments.findByIdAndTenantSlug(PARENT_ID, SLUG)).thenReturn(Optional.empty());

        assertApiError(
                () -> service.create(SLUG, ACTOR, "Ops", PARENT_ID), HttpStatus.NOT_FOUND, "DEPARTMENT_NOT_FOUND");
        verify(departments, never()).save(any());
    }

    @Test
    void createWithParentPublishesAuditWhenActorPresent() {
        Tenant tenant = stubTenant();
        Department parent = department(tenant, "Root");
        when(departments.existsByTenantSlugAndName(SLUG, "Ops")).thenReturn(false);
        when(departments.findByIdAndTenantSlug(PARENT_ID, SLUG)).thenReturn(Optional.of(parent));
        when(departments.save(any(Department.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Department created = service.create(SLUG, ACTOR, "Ops", PARENT_ID);

        assertEquals("Ops", created.getName());
        assertSame(parent, created.getParent());
        verify(events).publishEvent(any(com.procureflow.audit.application.AuditTrailLogged.class));
    }

    @Test
    void seedCreateWithoutActorPublishesNoAudit() {
        stubTenant();
        when(departments.existsByTenantSlugAndName(SLUG, "Ops")).thenReturn(false);
        when(departments.save(any(Department.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(SLUG, "Ops", null);

        verify(events, never()).publishEvent(any());
    }

    @Test
    void renameRejectsCollisionWithAnotherDepartment() {
        Department dept = department(stubTenant(), "Ops");
        when(departments.findByIdAndTenantSlug(DEPT_ID, SLUG)).thenReturn(Optional.of(dept));
        when(departments.existsByTenantSlugAndName(SLUG, "Sales")).thenReturn(true);

        assertApiError(() -> service.rename(SLUG, ACTOR, DEPT_ID, "Sales"), HttpStatus.CONFLICT, "DEPARTMENT_EXISTS");
    }

    @Test
    void renameToSameNameSkipsCollisionCheck() {
        Department dept = department(stubTenant(), "Ops");
        when(departments.findByIdAndTenantSlug(DEPT_ID, SLUG)).thenReturn(Optional.of(dept));
        when(departments.save(any(Department.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Department renamed = service.rename(SLUG, ACTOR, DEPT_ID, "Ops");

        assertEquals("Ops", renamed.getName());
        verify(departments, never()).existsByTenantSlugAndName(any(), eq("Ops"));
    }

    @Test
    void deleteRefusesNonEmptyDepartment() {
        Department dept = department(stubTenant(), "Ops");
        when(departments.findByIdAndTenantSlug(DEPT_ID, SLUG)).thenReturn(Optional.of(dept));
        when(memberships.countByDepartment_Id(DEPT_ID)).thenReturn(2L);

        assertApiError(() -> service.delete(SLUG, ACTOR, DEPT_ID), HttpStatus.CONFLICT, "DEPARTMENT_NOT_EMPTY");
        verify(departments, never()).delete(any());
    }

    @Test
    void deleteRemovesEmptyDepartmentAndAudits() {
        Department dept = department(stubTenant(), "Ops");
        when(departments.findByIdAndTenantSlug(DEPT_ID, SLUG)).thenReturn(Optional.of(dept));
        when(memberships.countByDepartment_Id(DEPT_ID)).thenReturn(0L);

        service.delete(SLUG, ACTOR, DEPT_ID);

        verify(departments).delete(dept);
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(captor.capture());
        assertTrue(captor.getValue() instanceof com.procureflow.audit.application.AuditTrailLogged);
    }

    @Test
    void scopedRejectsUnknownDepartment() {
        when(departments.findByIdAndTenantSlug(DEPT_ID, SLUG)).thenReturn(Optional.empty());

        assertApiError(() -> service.scoped(SLUG, DEPT_ID), HttpStatus.NOT_FOUND, "DEPARTMENT_NOT_FOUND");
    }

    private Tenant stubTenant() {
        Tenant tenant = new Tenant("Acme", SLUG);
        org.springframework.test.util.ReflectionTestUtils.setField(tenant, "id", TENANT_ID);
        when(tenants.findBySlug(SLUG)).thenReturn(Optional.of(tenant));
        return tenant;
    }

    private static Department department(Tenant tenant, String name) {
        Department dept = new Department(tenant, name);
        org.springframework.test.util.ReflectionTestUtils.setField(dept, "id", DEPT_ID);
        return dept;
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
