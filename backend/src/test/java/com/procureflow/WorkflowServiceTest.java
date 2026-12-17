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

import com.procureflow.approval.application.WorkflowService;
import com.procureflow.approval.domain.ApprovalStep;
import com.procureflow.approval.domain.ApprovalWorkflow;
import com.procureflow.approval.infrastructure.ApprovalAssignmentRepository;
import com.procureflow.approval.infrastructure.ApprovalStepRepository;
import com.procureflow.approval.infrastructure.ApprovalWorkflowRepository;
import com.procureflow.identity.application.UserLookup;
import com.procureflow.organization.application.TenantProvisioning;
import com.procureflow.shared.web.ApiException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

/** Unit rules for approval lane and step validation, scoping and limits. */
class WorkflowServiceTest {

    private static final String SLUG = "acme";
    private static final UUID TENANT_ID = UUID.randomUUID();
    private static final UUID WORKFLOW_ID = UUID.randomUUID();
    private static final UUID USER_ID = UUID.randomUUID();

    private ApprovalWorkflowRepository workflows;
    private ApprovalStepRepository steps;
    private TenantProvisioning tenants;
    private UserLookup users;
    private WorkflowService service;

    @BeforeEach
    void setUp() {
        workflows = mock(ApprovalWorkflowRepository.class);
        steps = mock(ApprovalStepRepository.class);
        tenants = mock(TenantProvisioning.class);
        users = mock(UserLookup.class);
        when(tenants.requireTenantId(SLUG)).thenReturn(TENANT_ID);
        service = new WorkflowService(workflows, steps, mock(ApprovalAssignmentRepository.class), tenants, users);
    }

    @Test
    void createRejectsMissingNameEscalationAndRange() {
        assertApiError(() -> service.create(SLUG, "  ", 0, null, 3), HttpStatus.BAD_REQUEST, "NAME_REQUIRED");
        assertApiError(() -> service.create(SLUG, null, 0, null, 3), HttpStatus.BAD_REQUEST, "NAME_REQUIRED");
        assertApiError(() -> service.create(SLUG, "Lane", 0, null, 0), HttpStatus.BAD_REQUEST, "INVALID_ESCALATION");
        assertApiError(() -> service.create(SLUG, "Lane", 1000, 1000L, 3), HttpStatus.BAD_REQUEST, "INVALID_RANGE");
        verify(workflows, never()).save(any());
    }

    @Test
    void createRejectsLaneLimit() {
        when(workflows.countByTenantId(TENANT_ID)).thenReturn(50L);

        assertApiError(() -> service.create(SLUG, "Lane", 0, null, 3), HttpStatus.CONFLICT, "WORKFLOW_LIMIT_REACHED");
        verify(workflows, never()).save(any());
    }

    @Test
    void createTrimsNameAndSavesLane() {
        when(workflows.save(any(ApprovalWorkflow.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApprovalWorkflow created = service.create(SLUG, "  Standard lane  ", 500, 1000L, 5);

        assertEquals("Standard lane", created.getName());
        assertEquals(500, created.getMinAmountMinor());
        assertEquals(1000L, created.getMaxAmountMinor());
        assertEquals(5, created.getEscalateAfterDays());
        assertTrue(created.isActive());
    }

    @Test
    void listUsesTenantScope() {
        List<ApprovalWorkflow> lanes = List.of(new ApprovalWorkflow(TENANT_ID, "Lane", 0, null, 3));
        when(workflows.findTop100ByTenantIdOrderByMinAmountMinorAsc(TENANT_ID)).thenReturn(lanes);

        assertSame(lanes, service.list(SLUG));
    }

    @Test
    void updateOnlyChangesProvidedFieldsAndValidatesEscalation() {
        ApprovalWorkflow workflow = new ApprovalWorkflow(TENANT_ID, "Old", 0, null, 3);
        when(workflows.findByIdAndTenantId(WORKFLOW_ID, TENANT_ID)).thenReturn(Optional.of(workflow));
        when(workflows.save(workflow)).thenReturn(workflow);

        ApprovalWorkflow updated = service.update(SLUG, WORKFLOW_ID, "  ", 7, false);

        assertEquals("Old", updated.getName());
        assertEquals(7, updated.getEscalateAfterDays());
        assertFalse(updated.isActive());
        assertApiError(
                () -> service.update(SLUG, WORKFLOW_ID, "Lane", 0, null), HttpStatus.BAD_REQUEST, "INVALID_ESCALATION");

        workflow.setName("Old");
        service.update(SLUG, WORKFLOW_ID, "  Renamed  ", null, null);
        assertEquals("Renamed", workflow.getName());
    }

    @Test
    void updateAndStepsRejectUnknownWorkflow() {
        when(workflows.findByIdAndTenantId(WORKFLOW_ID, TENANT_ID)).thenReturn(Optional.empty());

        assertApiError(
                () -> service.update(SLUG, WORKFLOW_ID, "Lane", null, null),
                HttpStatus.NOT_FOUND,
                "WORKFLOW_NOT_FOUND");
        assertApiError(() -> service.steps(SLUG, WORKFLOW_ID), HttpStatus.NOT_FOUND, "WORKFLOW_NOT_FOUND");
    }

    @Test
    void stepsListsOrderedStepsForOwnedWorkflow() {
        ApprovalWorkflow workflow = new ApprovalWorkflow(TENANT_ID, "Lane", 0, null, 3);
        List<ApprovalStep> laneSteps = List.of(new ApprovalStep(WORKFLOW_ID, 1, USER_ID));
        when(workflows.findByIdAndTenantId(WORKFLOW_ID, TENANT_ID)).thenReturn(Optional.of(workflow));
        when(steps.findTop50ByWorkflowIdOrderByStepOrderAsc(WORKFLOW_ID)).thenReturn(laneSteps);

        assertSame(laneSteps, service.steps(SLUG, WORKFLOW_ID));
    }

    @Test
    void addStepValidatesOrderApproverLimitAndDuplicates() {
        ApprovalWorkflow workflow = mock(ApprovalWorkflow.class);
        when(workflow.getId()).thenReturn(WORKFLOW_ID);
        when(workflows.findByIdAndTenantId(WORKFLOW_ID, TENANT_ID)).thenReturn(Optional.of(workflow));

        assertApiError(() -> service.addStep(SLUG, WORKFLOW_ID, 0, USER_ID), HttpStatus.BAD_REQUEST, "INVALID_STEP");

        when(users.existsInTenant(USER_ID, SLUG)).thenReturn(false);
        assertApiError(() -> service.addStep(SLUG, WORKFLOW_ID, 1, USER_ID), HttpStatus.NOT_FOUND, "USER_NOT_FOUND");

        when(users.existsInTenant(USER_ID, SLUG)).thenReturn(true);
        when(steps.countByWorkflowId(WORKFLOW_ID)).thenReturn(20L);
        assertApiError(() -> service.addStep(SLUG, WORKFLOW_ID, 1, USER_ID), HttpStatus.CONFLICT, "STEP_LIMIT_REACHED");

        when(steps.countByWorkflowId(WORKFLOW_ID)).thenReturn(1L);
        when(steps.existsByWorkflowIdAndStepOrder(WORKFLOW_ID, 1)).thenReturn(true);
        assertApiError(() -> service.addStep(SLUG, WORKFLOW_ID, 1, USER_ID), HttpStatus.CONFLICT, "STEP_EXISTS");

        when(steps.existsByWorkflowIdAndStepOrder(WORKFLOW_ID, 2)).thenReturn(false);
        when(steps.saveAndFlush(any(ApprovalStep.class))).thenThrow(new DataIntegrityViolationException("dup"));
        assertApiError(() -> service.addStep(SLUG, WORKFLOW_ID, 2, USER_ID), HttpStatus.CONFLICT, "STEP_EXISTS");
        verify(steps).saveAndFlush(any(ApprovalStep.class));
    }

    @Test
    void addStepPersistsValidStep() {
        ApprovalWorkflow workflow = mock(ApprovalWorkflow.class);
        when(workflow.getId()).thenReturn(WORKFLOW_ID);
        when(workflows.findByIdAndTenantId(WORKFLOW_ID, TENANT_ID)).thenReturn(Optional.of(workflow));
        when(users.existsInTenant(USER_ID, SLUG)).thenReturn(true);
        when(steps.countByWorkflowId(WORKFLOW_ID)).thenReturn(0L);
        when(steps.existsByWorkflowIdAndStepOrder(WORKFLOW_ID, 1)).thenReturn(false);
        when(steps.saveAndFlush(any(ApprovalStep.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ApprovalStep saved = service.addStep(SLUG, WORKFLOW_ID, 1, USER_ID);

        assertEquals(WORKFLOW_ID, saved.getWorkflowId());
        assertEquals(1, saved.getStepOrder());
        assertEquals(USER_ID, saved.getApproverId());
    }

    @Test
    void removeStepRequiresStepOwnedByWorkflow() {
        ApprovalWorkflow workflow = mock(ApprovalWorkflow.class);
        when(workflow.getId()).thenReturn(WORKFLOW_ID);
        when(workflows.findByIdAndTenantId(WORKFLOW_ID, TENANT_ID)).thenReturn(Optional.of(workflow));
        UUID stepId = UUID.randomUUID();
        when(steps.findById(stepId)).thenReturn(Optional.empty());

        assertApiError(() -> service.removeStep(SLUG, WORKFLOW_ID, stepId), HttpStatus.NOT_FOUND, "STEP_NOT_FOUND");

        ApprovalStep foreign = new ApprovalStep(UUID.randomUUID(), 1, USER_ID);
        when(steps.findById(stepId)).thenReturn(Optional.of(foreign));
        assertApiError(() -> service.removeStep(SLUG, WORKFLOW_ID, stepId), HttpStatus.NOT_FOUND, "STEP_NOT_FOUND");

        ApprovalStep owned = new ApprovalStep(WORKFLOW_ID, 1, USER_ID);
        when(steps.findById(stepId)).thenReturn(Optional.of(owned));
        service.removeStep(SLUG, WORKFLOW_ID, stepId);
        verify(steps).delete(owned);
        verify(steps, never()).delete(foreign);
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
