package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.procureflow.approval.domain.ApprovalDelegation;
import com.procureflow.approval.domain.ApprovalStep;
import com.procureflow.approval.domain.ApprovalWorkflow;
import com.procureflow.approval.infrastructure.ApprovalDelegationRepository;
import com.procureflow.approval.infrastructure.ApprovalStepRepository;
import com.procureflow.approval.infrastructure.ApprovalWorkflowRepository;
import com.procureflow.identity.api.AuthResponse;
import com.procureflow.identity.application.MailPort;
import com.procureflow.identity.domain.Invite;
import com.procureflow.identity.domain.User;
import com.procureflow.identity.infrastructure.InviteRepository;
import com.procureflow.identity.infrastructure.UserRepository;
import com.procureflow.organization.application.TenantProvisioning;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * Secondary admin lists are bounded by construction: the cap refuses new
 * rows at the write boundary, and the read methods are capped for legacy
 * data. One seeded tenant per case keeps the assertions deterministic.
 */
class WorkspaceCapsIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = postgresContainer();

    @MockitoBean
    private MailPort mail;

    @Autowired
    private TenantProvisioning tenants;

    @Autowired
    private UserRepository users;

    @Autowired
    private InviteRepository invites;

    @Autowired
    private ApprovalWorkflowRepository workflows;

    @Autowired
    private ApprovalStepRepository steps;

    @Autowired
    private ApprovalDelegationRepository delegations;

    @Test
    void openInvitesAreCappedAtOneHundred() {
        Fixture admin = provision(uniqueSlug("caps"));
        UUID tenantId = tenants.requireTenantId(admin.slug());
        User creator = users.findById(admin.userId()).orElseThrow();
        for (int i = 0; i < 100; i++) {
            invites.save(new Invite(
                    tenantId,
                    "invitee-" + i + "@" + admin.slug() + ".test",
                    "MEMBER",
                    "hash-" + UUID.randomUUID(),
                    Instant.now().plusSeconds(3600),
                    creator));
        }

        ResponseEntity<Map> response = post(
                "/api/v1/invites",
                admin.token(),
                Map.of("email", "one-more@" + admin.slug() + ".test", "roleNames", List.of("MEMBER")));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("INVITE_LIMIT_REACHED", response.getBody().get("code"));
    }

    @Test
    void approvalLanesAreCappedAtFifty() {
        Fixture admin = provision(uniqueSlug("caps"));
        UUID tenantId = tenants.requireTenantId(admin.slug());
        for (int i = 0; i < 50; i++) {
            workflows.save(new ApprovalWorkflow(tenantId, "Lane " + i, i * 1000L, (i + 1) * 1000L, 3));
        }

        ResponseEntity<Map> response = post(
                "/api/v1/approvals/workflows",
                admin.token(),
                Map.of("name", "One more", "minAmountMinor", 50000, "maxAmountMinor", 60000));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("WORKFLOW_LIMIT_REACHED", response.getBody().get("code"));
    }

    @Test
    void laneStepsAreCappedAtTwenty() {
        Fixture admin = provision(uniqueSlug("caps"));
        UUID workflowId = createWorkflow(admin.token());
        for (int i = 1; i <= 20; i++) {
            steps.save(new ApprovalStep(workflowId, i, admin.userId()));
        }

        ResponseEntity<Map> response = post(
                "/api/v1/approvals/workflows/" + workflowId + "/steps",
                admin.token(),
                Map.of("stepOrder", 21, "approverId", admin.userId()));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("STEP_LIMIT_REACHED", response.getBody().get("code"));
    }

    @Test
    void activeDelegationsAreCappedAtOneHundred() {
        Fixture admin = provision(uniqueSlug("caps"));
        UUID tenantId = tenants.requireTenantId(admin.slug());
        User member = users.findByTenantSlugAndEmail(admin.slug(), "member@" + admin.slug() + ".test")
                .orElseThrow();
        for (int i = 0; i < 100; i++) {
            delegations.save(new ApprovalDelegation(
                    tenantId, admin.userId(), member.getId(), Instant.now().plusSeconds(3600)));
        }

        ResponseEntity<Map> response = post(
                "/api/v1/approvals/delegations",
                admin.token(),
                Map.of(
                        "delegateId",
                        member.getId(),
                        "endsAt",
                        Instant.now().plusSeconds(7200).toString()));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("DELEGATION_LIMIT_REACHED", response.getBody().get("code"));
    }

    private UUID createWorkflow(String token) {
        ResponseEntity<Map> response = post(
                "/api/v1/approvals/workflows",
                token,
                Map.of("name", "Capped lane", "minAmountMinor", 0, "maxAmountMinor", 100000));
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return UUID.fromString(response.getBody().get("id").toString());
    }

    private Fixture provision(String slug) {
        ResponseEntity<AuthResponse> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        "boss@" + slug + ".test",
                        "password",
                        "correct-horse-123",
                        "tenantSlug",
                        slug,
                        "tenantName",
                        "Workspace " + slug),
                AuthResponse.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertNotNull(response.getBody().user());
        UUID adminId = response.getBody().user().id();
        ResponseEntity<Map> member = post(
                "/api/v1/users",
                response.getBody().accessToken(),
                Map.of(
                        "email",
                        "member@" + slug + ".test",
                        "password",
                        "correct-horse-123",
                        "roleNames",
                        List.of("MEMBER")));
        assertEquals(HttpStatus.CREATED, member.getStatusCode());
        return new Fixture(slug, response.getBody().accessToken(), adminId);
    }

    @SuppressWarnings("unchecked")
    private <T> ResponseEntity<T> post(String url, String token, Object body) {
        return rest.exchange(url, HttpMethod.POST, new HttpEntity<>(body, bearer(token)), (Class<T>) Map.class);
    }

    private record Fixture(String slug, String token, UUID userId) {}
}
