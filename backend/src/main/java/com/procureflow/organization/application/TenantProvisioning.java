package com.procureflow.organization.application;

import java.util.UUID;

/**
 * Cross-module port: tenant lifecycle for other modules. Identifiers travel
 * as primitives; entities never cross module boundaries.
 */
public interface TenantProvisioning {

    /** Creates the tenant plus default roles; 409 when the slug is taken. */
    UUID ensureTenant(String slug, String name);

    /** Existing tenant id, or 404. */
    UUID requireTenantId(String slug);

    boolean exists(String slug);
}
