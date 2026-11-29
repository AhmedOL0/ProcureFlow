package com.procureflow.organization.application;

import com.procureflow.audit.application.AuditTrailLogged;
import com.procureflow.organization.domain.Department;
import com.procureflow.organization.domain.Tenant;
import com.procureflow.organization.infrastructure.DepartmentRepository;
import com.procureflow.organization.infrastructure.MembershipRepository;
import com.procureflow.organization.infrastructure.TenantRepository;
import com.procureflow.shared.web.ApiException;
import com.procureflow.shared.web.Paged;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Department CRUD, always scoped to the caller's tenant. Deletes are refused
 * while memberships reference the department (explicit 409 instead of a raw
 * constraint violation).
 */
@Service
@Transactional
public class DepartmentService {

    private final DepartmentRepository departments;
    private final MembershipRepository memberships;
    private final TenantRepository tenants;
    private final ApplicationEventPublisher events;

    public DepartmentService(
            DepartmentRepository departments,
            MembershipRepository memberships,
            TenantRepository tenants,
            ApplicationEventPublisher events) {
        this.departments = departments;
        this.memberships = memberships;
        this.tenants = tenants;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Paged<Department> page(String tenantSlug, String query, int page, int size) {
        String terms = query == null || query.isBlank() ? "" : query;
        Page<Department> found =
                departments.findPageByTenantSlug(tenantSlug, terms, PageRequest.of(page, size));
        return Paged.of(found.getContent(), page, size, found.getTotalElements());
    }

    /** Grouped counts for the page; no per-department query. */
    @Transactional(readOnly = true)
    public Map<UUID, Long> memberCounts(String tenantSlug, List<UUID> departmentIds) {
        if (departmentIds == null || departmentIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> counts = new HashMap<>();
        for (Object[] row : memberships.countByDepartmentIds(departmentIds)) {
            counts.put((UUID) row[0], ((Number) row[1]).longValue());
        }
        return counts;
    }

    /** Seed path: no acting user, no audit row. */
    public Department create(String tenantSlug, String name, UUID parentId) {
        return create(tenantSlug, null, name, parentId);
    }

    public Department create(String tenantSlug, UUID actorId, String name, UUID parentId) {
        if (departments.existsByTenantSlugAndName(tenantSlug, name)) {
            throw ApiException.conflict("DEPARTMENT_EXISTS", "A department with this name already exists");
        }
        Tenant tenant = tenants
                .findBySlug(tenantSlug)
                .orElseThrow(() -> ApiException.notFound("TENANT_NOT_FOUND", "Workspace not found"));
        Department department = new Department(tenant, name);
        if (parentId != null) {
            Department parent = departments
                    .findByIdAndTenantSlug(parentId, tenantSlug)
                    .orElseThrow(() -> ApiException.notFound("DEPARTMENT_NOT_FOUND", "Parent department not found"));
            department.setParent(parent);
        }
        Department created = departments.save(department);
        if (actorId != null) {
            events.publishEvent(AuditTrailLogged.now(
                    tenantSlug, actorId, "DEPARTMENT_CREATED", "department", created.getId(), null,
                    Map.of("name", created.getName())));
        }
        return created;
    }

    public Department rename(String tenantSlug, UUID actorId, UUID id, String name) {
        Department department = scoped(tenantSlug, id);
        if (!department.getName().equals(name) && departments.existsByTenantSlugAndName(tenantSlug, name)) {
            throw ApiException.conflict("DEPARTMENT_EXISTS", "A department with this name already exists");
        }
        String before = department.getName();
        department.setName(name);
        Department saved = departments.save(department);
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "DEPARTMENT_RENAMED", "department", saved.getId(),
                Map.of("name", before), Map.of("name", saved.getName())));
        return saved;
    }

    public void delete(String tenantSlug, UUID actorId, UUID id) {
        Department department = scoped(tenantSlug, id);
        if (memberships.countByDepartment_Id(id) > 0) {
            throw ApiException.conflict("DEPARTMENT_NOT_EMPTY", "Department still has members; move them first");
        }
        departments.delete(department);
        events.publishEvent(AuditTrailLogged.now(
                tenantSlug, actorId, "DEPARTMENT_DELETED", "department", id,
                Map.of("name", department.getName()), null));
    }

    @Transactional(readOnly = true)
    public Department scoped(String tenantSlug, UUID id) {
        return departments
                .findByIdAndTenantSlug(id, tenantSlug)
                .orElseThrow(() -> ApiException.notFound("DEPARTMENT_NOT_FOUND", "Department not found"));
    }
}
