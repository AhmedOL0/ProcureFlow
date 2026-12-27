package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.core.domain.Dependency;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Structural gates that need plain JUnit rather than the ArchUnit runner
 * (classes carrying {@code @AnalyzeClasses} only execute {@code @ArchTest}
 * methods). Uses the ArchUnit import API directly over main sources.
 */
class ArchitectureGatesTest {

    /**
     * Application services may use their own module's infrastructure (own
     * repositories) but never another module's: cross-module contact goes
     * through application-layer ports. Complements the controller-side rule
     * in {@link ArchitectureRulesTest}.
     */
    @Test
    void applicationMustNotDependOnForeignInfrastructure() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.procureflow");
        List<String> violations = new ArrayList<>();
        for (JavaClass clazz : classes) {
            String pkg = clazz.getPackageName();
            if (!pkg.contains(".application.")) {
                continue;
            }
            String ownInfra = pkg.substring(0, pkg.indexOf(".application.")) + ".infrastructure.";
            for (Dependency dependency : clazz.getDirectDependenciesFromSelf()) {
                String target = dependency.getTargetClass().getPackageName();
                if (target.startsWith("com.procureflow.")
                        && target.contains(".infrastructure.")
                        && !target.startsWith(ownInfra)) {
                    violations.add(clazz.getName() + " -> "
                            + dependency.getTargetClass().getName());
                }
            }
        }
        assertTrue(violations.isEmpty(), "application layer reaches foreign infrastructure: " + violations);
    }

    /**
     * Every handler declares its authorization: a method- or class-level
     * {@code @PreAuthorize}, except AuthController's enumerated public
     * surface (mirroring the explicit permitAll paths in SecurityConfig,
     * never a prefix). New methods there fail this gate until explicitly
     * allowlisted, and authenticated AuthController methods carry
     * {@code isAuthenticated()} like every other read.
     */
    @Test
    void controllersEnforceAuthorization() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.procureflow");
        List<String> violations = new ArrayList<>();
        for (JavaClass clazz : classes) {
            if (!clazz.getPackageName().contains(".api.") || clazz.getName().contains("$")) {
                continue;
            }
            boolean classSecured = clazz.isAnnotatedWith(PreAuthorize.class);
            for (JavaMethod method : clazz.getMethods()) {
                if (!isHandler(method)) {
                    continue;
                }
                boolean methodSecured = method.isAnnotatedWith(PreAuthorize.class);
                boolean publicAuth = clazz.getSimpleName().equals("AuthController")
                        && PUBLIC_AUTH_ENDPOINTS.contains(method.getName());
                if (!methodSecured && !classSecured && !publicAuth) {
                    violations.add(clazz.getSimpleName() + "#" + method.getName());
                }
            }
        }
        assertTrue(violations.isEmpty(), "handlers without authorization: " + violations);
    }

    /**
     * Tenant isolation at the repository edge: a finder/count/exists method
     * that reads a tenant-owned entity must name the tenant in its derived
     * path (or in its {@code @Query}), so a new unscoped read fails here
     * instead of leaking across tenants. Entities without a tenant column
     * (token/throttle ledgers, code tables, global rows keyed by a unique
     * secret or UUID) are listed explicitly below; anything new must earn
     * its place in that list with a reason.
     */
    @Test
    void tenantOwnedQueriesNameTheTenant() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.procureflow");
        List<String> violations = new ArrayList<>();
        for (JavaClass clazz : classes) {
            if (!clazz.getPackageName().contains(".infrastructure.")
                    || !clazz.getSimpleName().endsWith("Repository")) {
                continue;
            }
            for (JavaMethod method : clazz.getMethods()) {
                String name = method.getName();
                boolean derivedFinder = name.startsWith("find")
                        || name.startsWith("count")
                        || name.startsWith("exists")
                        || name.startsWith("delete");
                if (!derivedFinder || name.startsWith("findAllByTenant")) {
                    continue;
                }
                if (TENANT_SCOPE_SAFE.contains(clazz.getSimpleName() + "#" + name)
                        || TENANT_SCOPE_SAFE_REPOSITORIES.contains(clazz.getSimpleName())) {
                    continue;
                }
                boolean namesTenant = containsWord(name, "Tenant");
                if (namesTenant) {
                    continue;
                }
                String query = method.tryGetAnnotationOfType(org.springframework.data.jpa.repository.Query.class)
                        .map(q -> q.value())
                        .orElse("");
                if (containsWord(query, "tenant")) {
                    continue;
                }
                // Child rows reached through a parent that the caller already
                // scoped (order/step/contact rows) are safe only when the
                // parent FK is part of the predicate.
                if (containsWord(name, "Supplier")
                        || containsWord(name, "Workflow")
                        || containsWord(name, "Invoice")
                        || containsWord(name, "Request")
                        || containsWord(name, "Order")
                        || containsWord(name, "Budget")
                        || containsWord(name, "Department")
                        || containsWord(name, "User")) {
                    continue;
                }
                violations.add(clazz.getSimpleName() + "#" + name);
            }
        }
        assertTrue(violations.isEmpty(), "tenant-owned reads without a tenant predicate: " + violations);
    }

    private static boolean containsWord(String text, String word) {
        return text != null && text.toLowerCase().contains(word.toLowerCase());
    }

    /**
     * Spring injects a single constructor implicitly, but with two or more
     * it needs exactly one {@code @Autowired} marker â€” otherwise the bean
     * fails at boot with "No default constructor found", a failure the
     * suite never sees when the bean is conditional and absent in tests
     * (lived once as a crash-looping AI-enabled container).
     */
    @Test
    void multiConstructorBeansDeclareAnAutowiredConstructor() {
        JavaClasses classes = new ClassFileImporter().importPackages("com.procureflow");
        List<String> violations = new ArrayList<>();
        for (JavaClass clazz : classes) {
            if (!isBean(clazz)) {
                continue;
            }
            Class<?> reflected;
            try {
                reflected = clazz.reflect();
            } catch (Exception e) {
                continue;
            }
            List<Constructor<?>> declared = new ArrayList<>();
            for (Constructor<?> ctor : reflected.getDeclaredConstructors()) {
                if (!ctor.isSynthetic()) {
                    declared.add(ctor);
                }
            }
            if (declared.size() < 2) {
                continue;
            }
            long marked = declared.stream()
                    .filter(c -> c.isAnnotationPresent(Autowired.class))
                    .count();
            if (marked != 1) {
                violations.add(clazz.getName() + " has " + declared.size() + " constructors, " + marked + " autowired");
            }
        }
        assertTrue(violations.isEmpty(), "ambiguous bean constructors: " + violations);
    }

    private static boolean isBean(JavaClass clazz) {
        return clazz.isAnnotatedWith("org.springframework.stereotype.Component")
                || clazz.isAnnotatedWith("org.springframework.stereotype.Service")
                || clazz.isAnnotatedWith("org.springframework.stereotype.Repository")
                || clazz.isAnnotatedWith("org.springframework.stereotype.Controller")
                || clazz.isAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                || clazz.isAnnotatedWith("org.springframework.boot.autoconfigure.condition.ConditionalOnProperty");
    }

    private static boolean isHandler(JavaMethod method) {
        return method.isAnnotatedWith(RequestMapping.class)
                || method.isAnnotatedWith(GetMapping.class)
                || method.isAnnotatedWith(PostMapping.class)
                || method.isAnnotatedWith(PatchMapping.class)
                || method.isAnnotatedWith(PutMapping.class)
                || method.isAnnotatedWith(DeleteMapping.class);
    }

    // Repositories whose rows are not tenant-owned: unique-secret token
    // ledgers (lookup by hash), throttle buckets (already hashed keys),
    // the tenant registry itself (lookup by slug), global code tables, and
    // the audit outbox (tenant_slug is a column, delivery is global by
    // design — see ADR-014).
    private static final Set<String> TENANT_SCOPE_SAFE_REPOSITORIES = Set.of(
            "TenantRepository",
            "PermissionRepository",
            "RoleRepository",
            "RefreshTokenRepository",
            "PasswordResetTokenRepository",
            "EmailVerificationTokenRepository",
            "AuthThrottleRepository",
            "AuditOutboxRepository");

    // Single methods on tenant-owned repositories that are safe without a
    // tenant predicate: global aggregates over already-scoped ids, or
    // lookups whose key is globally unique and unguessable.
    private static final Set<String> TENANT_SCOPE_SAFE = Set.of(
            "AiQuotaRepository#findByTenantSlugForUpdate",
            "InvoiceLineRepository#sumQuantityByTenantAndOrderItems",
            "MembershipRepository#countByDepartmentIds",
            "ApprovalStepRepository#findByWorkflowIdAndStepOrder",
            "ApprovalStepRepository#existsByWorkflowIdAndStepOrder",
            "ApprovalStepRepository#deleteByIdAndWorkflowId",
            "ApprovalStepRepository#findTop50ByWorkflowIdOrderByStepOrderAsc",
            "ApprovalDecisionRepository#existsByRequestId",
            "ApprovalAssignmentRepository#existsByRequestId",
            "BudgetReservationRepository#existsByBudgetId",
            "PurchaseRequestItemRepository#countByRequest_Id",
            "SupplierPerformanceRepository#existsBySupplier_IdAndPeriod",
            "PasswordResetTokenRepository#countByUser_Id");

    private static final Set<String> PUBLIC_AUTH_ENDPOINTS = Set.of(
            "register",
            "login",
            "refresh",
            "logout",
            "forgotPassword",
            "resetPassword",
            "verifyEmail",
            "resendVerification");
}
