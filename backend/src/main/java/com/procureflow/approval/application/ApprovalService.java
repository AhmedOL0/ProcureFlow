package com.procureflow.approval.application;

import com.procureflow.approval.domain.ApprovalAssignment;
import com.procureflow.approval.domain.ApprovalDecision;
import com.procureflow.approval.domain.ApprovalStep;
import com.procureflow.approval.domain.ApprovalWorkflow;
import com.procureflow.approval.infrastructure.ApprovalAssignmentRepository;
import com.procureflow.approval.infrastructure.ApprovalDecisionRepository;
import com.procureflow.approval.infrastructure.ApprovalDelegationRepository;
import com.procureflow.approval.infrastructure.ApprovalStepRepository;
import com.procureflow.approval.infrastructure.ApprovalWorkflowRepository;
import com.procureflow.audit.application.AuditTrailLogged;
import com.procureflow.budget.application.BudgetReservationPort;
import com.procureflow.identity.application.PermissionCodes;
import com.procureflow.identity.application.UserLookup;
import io.micrometer.core.instrument.MeterRegistry;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.procurement.application.RequestDecisionPort;
import com.procureflow.shared.web.ApiException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records immutable approve/reject verdicts on submitted purchase requests.
 * The request row is locked (FOR UPDATE) before the verdict is stored, and the
 * status flip commits in the same transaction — concurrent deciders serialize
 * and exactly one wins.
 *
 * <p>When a workflow matches the request total, the request is pinned to its
 * current step and only that step's approver (or an active delegate) may
 * decide; overdue steps escalate to the next level first. Without a matching
 * workflow the slice-1 rule holds: any approver or active delegate may decide.
 */
@Service
public class ApprovalService {

    private final ApprovalDecisionRepository decisions;
    private final ApprovalDelegationRepository delegations;
    private final ApprovalWorkflowRepository workflows;
    private final ApprovalStepRepository steps;
    private final ApprovalAssignmentRepository assignments;
    private final RequestDecisionPort requests;
    private final BudgetReservationPort budgets;
    private final ApplicationEventPublisher events;
    private final MeterRegistry meters;
    private final TenantProvisioning tenants;
    private final UserLookup users;

    public ApprovalService(
            ApprovalDecisionRepository decisions,
            ApprovalDelegationRepository delegations,
            ApprovalWorkflowRepository workflows,
            ApprovalStepRepository steps,
            ApprovalAssignmentRepository assignments,
            RequestDecisionPort requests,
            BudgetReservationPort budgets,
            ApplicationEventPublisher events,
            MeterRegistry meters,
            TenantProvisioning tenants,
            UserLookup users) {
        this.decisions = decisions;
        this.delegations = delegations;
        this.workflows = workflows;
        this.steps = steps;
        this.assignments = assignments;
        this.requests = requests;
        this.budgets = budgets;
        this.events = events;
        this.meters = meters;
        this.tenants = tenants;
        this.users = users;
    }

    @Transactional
    public ApprovalDecision decide(
            String tenantSlug, UUID requestId, UUID deciderId, boolean approver, boolean approved, String comment) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        RequestDecisionPort.LockedRequest locked = requests.lock(tenantSlug, requestId);
        if (!"SUBMITTED".equals(locked.status())) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only submitted requests can be decided");
        }
        // Four-eyes control: the person who raised the request can never be
        // the one who approves or rejects it, regardless of permissions or
        // workflow assignment. This is a hard product rule, not a hint.
        if (deciderId.equals(locked.requesterId())) {
            throw ApiException.forbidden(
                    "SELF_APPROVAL_FORBIDDEN", "Requesters cannot decide their own requests");
        }
        if (decisions.existsByRequestId(requestId)) {
            throw ApiException.conflict("ALREADY_DECIDED", "This request already has a decision");
        }
        ApprovalAssignment assignment = attached(tenantId, tenantSlug, locked);
        UUID requiredApprover = currentApprover(assignment);
        if (requiredApprover != null) {
            // A delegation only covers the step its delegator owns. The
            // delegator must still hold the approver permission at decision
            // time; a revoked role invalidates the grant immediately.
            boolean delegated = !requiredApprover.equals(deciderId)
                    && delegations.existsActiveForDelegator(
                            tenantId, requiredApprover, deciderId, Instant.now())
                    && users.hasPermission(
                            requiredApprover, tenantSlug, PermissionCodes.PROCUREMENT_APPROVE);
            if (!requiredApprover.equals(deciderId) && !delegated) {
                throw ApiException.forbidden(
                        "NOT_ASSIGNED",
                        "Only the assigned approver or that approver's active delegate can decide");
            }
        } else if (!approver && !isActiveApproverDelegate(tenantSlug, tenantId, deciderId)) {
            throw ApiException.forbidden(
                    "NOT_APPROVER", "Only an approver or an approver's active delegate can decide");
        }
        try {
            ApprovalDecision decision = new ApprovalDecision(
                    tenantId,
                    requestId,
                    deciderId,
                    approved ? ApprovalDecision.Decision.APPROVED : ApprovalDecision.Decision.REJECTED,
                    comment);
            decisions.saveAndFlush(decision);
            requests.applyDecision(tenantSlug, requestId, approved);
            if (approved) {
                budgets.reserve(tenantSlug, requestId, locked.totalMinor(), locked.currency());
            }
            events.publishEvent(PurchaseRequestDecided.now(
                    tenantSlug, requestId, locked.requesterId(), deciderId, approved, comment));
            Map<String, Object> after = new HashMap<>();
            after.put("status", approved ? "APPROVED" : "REJECTED");
            after.put("deciderId", deciderId.toString());
            if (comment != null) {
                after.put("comment", comment);
            }
            events.publishEvent(AuditTrailLogged.now(
                    tenantSlug, deciderId, "REQUEST_DECIDED", "purchase_request", requestId,
                    Map.of("status", "SUBMITTED"), after));
            meters.counter("procureflow.decisions", "verdict", approved ? "approved" : "rejected").increment();
            return decision;
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("ALREADY_DECIDED", "This request already has a decision");
        }
    }

    @Transactional(readOnly = true)
    public ApprovalDecision getForRequest(String tenantSlug, UUID requestId) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        return decisions
                .findByTenantIdAndRequestId(tenantId, requestId)
                .orElseThrow(() -> ApiException.notFound("DECISION_NOT_FOUND", "No decision recorded for this request"));
    }

    /** One query for a page of decisions; ids from another tenant stay out. */
    @Transactional(readOnly = true)
    public List<ApprovalDecision> decisionsFor(String tenantSlug, List<UUID> requestIds) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        if (requestIds == null || requestIds.isEmpty()) {
            return List.of();
        }
        return decisions.findAllByTenantIdAndRequestIdIn(tenantId, requestIds);
    }

    /** Pins a submitted request to its matching workflow, or returns the existing pin. */
    @Transactional
    public Optional<ApprovalAssignment> attach(String tenantSlug, UUID requestId) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        RequestDecisionPort.LockedRequest locked = requests.lock(tenantSlug, requestId);
        if (!"SUBMITTED".equals(locked.status())) {
            throw ApiException.conflict("INVALID_TRANSITION", "Only submitted requests enter approval");
        }
        return Optional.ofNullable(attached(tenantId, tenantSlug, locked));
    }

    /** Current step view for one request; empty when no workflow matched. */
    @Transactional
    public Optional<AssignmentView> state(String tenantSlug, UUID requestId) {
        UUID tenantId = tenants.requireTenantId(tenantSlug);
        // A read lock keeps the tenant check first (404 across tenants) without writing.
        requests.lock(tenantSlug, requestId);
        return assignments
                .findByTenantIdAndRequestId(tenantId, requestId)
                .flatMap(assignment -> currentStep(assignment).map(step -> new AssignmentView(
                        assignment.getWorkflowId(),
                        step.getStepOrder(),
                        step.getApproverId(),
                        assignment.getDueAt(),
                        assignment.isEscalated())));
    }

    /**
     * Advances up to {@code limit} overdue assignments one level. Each batch
     * is its own transaction, so the hourly sweep never holds one transaction
     * (or one database connection) for the whole backlog. Workflows and steps
     * load once per batch instead of twice per row.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int escalateBatch(Instant now, int limit) {
        return escalateBatchInternal(now, limit);
    }

    /**
     * Test/backstop entry point: processes the current overdue set in one
     * transaction. The scheduled driver uses {@link #escalateBatch} so a large
     * backlog is paged.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int escalateOverdue(Instant now) {
        return escalateBatchInternal(now, 500);
    }

    private int escalateBatchInternal(Instant now, int limit) {
        List<ApprovalAssignment> due = assignments.findEscalatable(now, PageRequest.of(0, limit));
        if (due.isEmpty()) {
            return 0;
        }
        Set<UUID> workflowIds =
                due.stream().map(ApprovalAssignment::getWorkflowId).collect(Collectors.toSet());
        Map<UUID, ApprovalWorkflow> workflowsById = workflows.findAllById(workflowIds).stream()
                .collect(Collectors.toMap(ApprovalWorkflow::getId, Function.identity()));
        Map<UUID, List<ApprovalStep>> stepsByWorkflow = new HashMap<>();
        for (ApprovalStep step : steps.findAllByWorkflowIdInOrderByWorkflowIdAscStepOrderAsc(workflowIds)) {
            stepsByWorkflow.computeIfAbsent(step.getWorkflowId(), id -> new ArrayList<>()).add(step);
        }
        int advanced = 0;
        for (ApprovalAssignment assignment : due) {
            // Tenant-scoped: a corrupted link must not escalate one tenant's
            // request under another tenant's lane.
            ApprovalWorkflow workflow = workflowsById.get(assignment.getWorkflowId());
            if (workflow == null || !workflow.getTenantId().equals(assignment.getTenantId())) {
                continue;
            }
            Optional<ApprovalStep> next = stepsByWorkflow
                    .getOrDefault(workflow.getId(), List.of())
                    .stream()
                    .filter(step -> step.getStepOrder() > assignment.getCurrentStepOrder())
                    .findFirst();
            if (next.isEmpty()) {
                continue;
            }
            assignment.escalateTo(
                    next.get().getStepOrder(), now.plusSeconds(workflow.getEscalateAfterDays() * 86400L));
            assignments.save(assignment);
            advanced++;
        }
        return advanced;
    }

    private ApprovalAssignment attached(
            UUID tenantId, String tenantSlug, RequestDecisionPort.LockedRequest locked) {
        Optional<ApprovalAssignment> existing =
                assignments.findByTenantIdAndRequestId(tenantId, locked.requestId());
        if (existing.isPresent()) {
            advanceIfOverdue(existing.get(), Instant.now());
            return existing.get();
        }
        List<ApprovalWorkflow> lanes = workflows.findAllByTenantIdOrderByMinAmountMinorAsc(tenantId);
        // One fetch for every lane's steps — previously one query per lane
        // plus a re-fetch of the winner. Same snapshot, identical
        // most-specific-lower-bound match over the ordered lanes.
        Map<UUID, List<ApprovalStep>> stepsByWorkflow = new HashMap<>();
        if (!lanes.isEmpty()) {
            for (ApprovalStep step : steps.findAllByWorkflowIdInOrderByWorkflowIdAscStepOrderAsc(
                    lanes.stream().map(ApprovalWorkflow::getId).toList())) {
                stepsByWorkflow.computeIfAbsent(step.getWorkflowId(), id -> new ArrayList<>()).add(step);
            }
        }
        Optional<ApprovalWorkflow> match = lanes.stream()
                .filter(ApprovalWorkflow::isActive)
                .filter(w -> w.matches(locked.totalMinor()))
                .filter(w -> !stepsByWorkflow.getOrDefault(w.getId(), List.of()).isEmpty())
                .reduce((first, second) -> second);
        if (match.isEmpty()) {
            return null;
        }
        ApprovalWorkflow workflow = match.get();
        ApprovalStep first = stepsByWorkflow.get(workflow.getId()).get(0);
        try {
            return assignments.saveAndFlush(new ApprovalAssignment(
                    tenantId,
                    locked.requestId(),
                    workflow.getId(),
                    first.getStepOrder(),
                    Instant.now().plusSeconds(workflow.getEscalateAfterDays() * 86400L)));
        } catch (DataIntegrityViolationException e) {
            return assignments
                    .findByTenantIdAndRequestId(tenantId, locked.requestId())
                    .orElseThrow(() -> ApiException.conflict("ALREADY_ASSIGNED", "This request is already in approval"));
        }
    }

    private boolean advanceIfOverdue(ApprovalAssignment assignment, Instant now) {
        if (!assignment.isOverdue(now)) {
            return false;
        }
        // Tenant-scoped lookup: the scheduler sweeps all tenants, so a bare
        // findById could escalate one tenant's assignment under another
        // tenant's lane. A foreign workflow answers empty and skips.
        // Tenant-scoped lookup: the scheduler sweeps all tenants, so a bare
        // findById could escalate one tenant's assignment under another
        // tenant's lane. A foreign workflow answers empty and skips.
        Optional<ApprovalWorkflow> workflow =
                workflows.findByIdAndTenantId(assignment.getWorkflowId(), assignment.getTenantId());
        if (workflow.isEmpty()) {
            return false;
        }
        List<ApprovalStep> ordered =
                steps.findAllByWorkflowIdOrderByStepOrderAsc(assignment.getWorkflowId());
        Optional<ApprovalStep> next = ordered.stream()
                .filter(s -> s.getStepOrder() > assignment.getCurrentStepOrder())
                .findFirst();
        if (next.isEmpty()) {
            return false;
        }
        assignment.escalateTo(
                next.get().getStepOrder(), now.plusSeconds(workflow.get().getEscalateAfterDays() * 86400L));
        assignments.save(assignment);
        return true;
    }

    private UUID currentApprover(ApprovalAssignment assignment) {
        if (assignment == null) {
            return null;
        }
        return currentStep(assignment).map(ApprovalStep::getApproverId).orElse(null);
    }

    private Optional<ApprovalStep> currentStep(ApprovalAssignment assignment) {
        return steps.findByWorkflowIdAndStepOrder(assignment.getWorkflowId(), assignment.getCurrentStepOrder());
    }

    /**
     * Without a workflow there is no step to scope to; the delegate may act
     * only for a delegator who still holds the approver permission.
     */
    private boolean isActiveApproverDelegate(String tenantSlug, UUID tenantId, UUID deciderId) {
        return delegations.findActiveForDelegate(tenantId, deciderId, Instant.now()).stream()
                .anyMatch(delegation -> users.hasPermission(
                        delegation.getDelegatorId(), tenantSlug, PermissionCodes.PROCUREMENT_APPROVE));
    }

    public record AssignmentView(UUID workflowId, int stepOrder, UUID approverId, Instant dueAt, boolean escalated) {
    }
}
