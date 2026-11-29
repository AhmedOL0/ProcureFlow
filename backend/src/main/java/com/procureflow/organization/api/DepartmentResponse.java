package com.procureflow.organization.api;

import com.procureflow.organization.domain.Department;
import java.util.UUID;

public record DepartmentResponse(UUID id, String name, UUID parentId, long memberCount) {

    public static DepartmentResponse from(Department department) {
        return from(department, 0);
    }

    public static DepartmentResponse from(Department department, long memberCount) {
        return new DepartmentResponse(
                department.getId(),
                department.getName(),
                department.getParent() == null ? null : department.getParent().getId(),
                memberCount);
    }
}
