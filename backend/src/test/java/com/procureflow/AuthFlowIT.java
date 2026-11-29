package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

import com.procureflow.identity.api.AuthResponse;
import com.procureflow.identity.application.MailPort;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * End-to-end authentication journeys against the running API: tenant
 * provisioning on register, login (including multi-tenant disambiguation),
 * refresh rotation with theft detection, logout, and the failure paths.
 */
class AuthFlowIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = postgresContainer();

    @MockitoBean
    private MailPort mail;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void loginThrottledAfterRepeatedFailures() {
        // Unknown account: the throttle fires before the lookup, so no
        // setup is needed and nothing about the account leaks either way.
        String email = "stuffed-" + uniqueSlug("acme") + "@test.local";
        for (int i = 0; i < 10; i++) {
            assertEquals(
                    HttpStatus.UNAUTHORIZED,
                    rest.postForEntity(
                                    "/api/v1/auth/login",
                                    Map.of("email", email, "password", "wrong-password-1"),
                                    String.class)
                            .getStatusCode());
        }
        ResponseEntity<String> throttled = rest.postForEntity(
                "/api/v1/auth/login", Map.of("email", email, "password", "wrong-password-1"), String.class);
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, throttled.getStatusCode());
        assertNotNull(throttled.getBody());
        assertTrue(throttled.getBody().contains("TOO_MANY_REQUESTS"));
    }

    @Test
    void registerCreatesTenantAndAdminWithTokens() {
        String slug = uniqueSlug("acme");

        ResponseEntity<AuthResponse> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email", "ada@" + slug + ".test",
                        "password", "correct-horse-123",
                        "firstName", "Ada",
                        "tenantSlug", slug,
                        "tenantName", "Acme Inc"),
                AuthResponse.class);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        AuthResponse body = response.getBody();
        assertNotNull(body);
        assertNotNull(body.accessToken());
        assertNotNull(body.refreshToken());
        assertEquals("Bearer", body.tokenType());
        assertEquals(slug, body.user().tenantSlug());
        assertTrue(body.user().roles().contains("TENANT_ADMIN"));
    }

    @Test
    void oversizedRegistrationFieldsAnswerValidationError() {
        ResponseEntity<String> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email", "boss@oversize.test",
                        "password", "correct-horse-123",
                        "tenantSlug", "a".repeat(101),
                        "tenantName", "Workspace"),
                String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("VALIDATION_FAILED"));
    }

    @Test
    void resetRedemptionIsThrottledPerIp() {
        for (int attempt = 0; attempt < 60; attempt++) {
            ResponseEntity<String> response = rest.postForEntity(
                    "/api/v1/auth/reset-password",
                    Map.of("token", "bad-token-" + attempt, "newPassword", "correct-horse-123"),
                    String.class);
            assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        }

        ResponseEntity<String> blocked = rest.postForEntity(
                "/api/v1/auth/reset-password",
                Map.of("token", "bad-token-over-limit", "newPassword", "correct-horse-123"),
                String.class);

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatusCode());
        assertNotNull(blocked.getBody());
        assertTrue(blocked.getBody().contains("TOO_MANY_REQUESTS"));
    }

    @Test
    void verificationMailSeesTheCommittedUserRow() {
        String slug = uniqueSlug("acme");
        String email = "ada@" + slug + ".test";
        AtomicBoolean rowVisible = new AtomicBoolean(false);
        doAnswer(invocation -> {
                    // A separate auto-commit connection can only see the row
                    // once the registration transaction has committed.
                    Integer rows =
                            jdbc.queryForObject("select count(*) from users where email = ?", Integer.class, email);
                    rowVisible.set(rows != null && rows > 0);
                    return null;
                })
                .when(mail)
                .send(any());

        register(slug, email);

        assertTrue(rowVisible.get(), "verification mail must run after the user row commits");
        verify(mail, org.mockito.Mockito.atLeastOnce()).send(any());
    }

    @Test
    void registerJoinRequiresAnInvite() {
        String slug = uniqueSlug("acme");
        AuthResponse admin = register(slug, "boss@" + slug + ".test");

        ResponseEntity<String> refused = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of("email", "min@" + slug + ".test", "password", "correct-horse-123", "tenantSlug", slug),
                String.class);

        assertEquals(HttpStatus.FORBIDDEN, refused.getStatusCode());
        assertNotNull(refused.getBody());
        assertTrue(refused.getBody().contains("INVITE_REQUIRED"));
    }

    @Test
    void registerJoinsWithALiveInvite() {
        String slug = uniqueSlug("acme");
        AuthResponse admin = register(slug, "boss@" + slug + ".test");
        String token = inviteToken(admin.accessToken(), "min@" + slug + ".test", List.of("MEMBER"));

        ResponseEntity<AuthResponse> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        "min@" + slug + ".test",
                        "password",
                        "correct-horse-123",
                        "tenantSlug",
                        slug,
                        "inviteToken",
                        token),
                AuthResponse.class);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().user().roles().contains("MEMBER"));
        assertTrue(response.getBody().user().verified());

        // Single use: the same token is spent.
        ResponseEntity<String> replay = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        "min2@" + slug + ".test",
                        "password",
                        "correct-horse-123",
                        "tenantSlug",
                        slug,
                        "inviteToken",
                        token),
                String.class);
        assertEquals(HttpStatus.FORBIDDEN, replay.getStatusCode());
    }

    @Test
    void duplicateEmailInSameTenantIsConflict() {
        String slug = uniqueSlug("acme");
        register(slug, "ada@" + slug + ".test");

        ResponseEntity<String> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of("email", "ada@" + slug + ".test", "password", "correct-horse-123", "tenantSlug", slug),
                String.class);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("EMAIL_IN_USE"));
    }

    @Test
    void weakPasswordIsRejected() {
        ResponseEntity<String> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        "tiny@" + uniqueSlug("acme") + ".test",
                        "password",
                        "short",
                        "tenantSlug",
                        uniqueSlug("acme")),
                String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void loginSucceedsAndWrongPasswordFails() {
        String slug = uniqueSlug("acme");
        String email = "ada@" + slug + ".test";
        register(slug, email);

        ResponseEntity<AuthResponse> ok = rest.postForEntity(
                "/api/v1/auth/login", Map.of("email", email, "password", "correct-horse-123"), AuthResponse.class);
        assertEquals(HttpStatus.OK, ok.getStatusCode());
        assertNotNull(ok.getBody());
        assertNotNull(ok.getBody().accessToken());

        ResponseEntity<String> denied = rest.postForEntity(
                "/api/v1/auth/login", Map.of("email", email, "password", "wrong-password-1"), String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, denied.getStatusCode());
    }

    @Test
    void sameEmailInTwoTenantsRequiresDisambiguation() {
        String email = "sam@" + uniqueSlug("shared") + ".test";
        String slugA = uniqueSlug("alpha");
        String slugB = uniqueSlug("beta");
        register(slugA, email);
        register(slugB, email);

        ResponseEntity<String> ambiguous = rest.postForEntity(
                "/api/v1/auth/login", Map.of("email", email, "password", "correct-horse-123"), String.class);
        assertEquals(HttpStatus.CONFLICT, ambiguous.getStatusCode());
        assertNotNull(ambiguous.getBody());
        assertTrue(ambiguous.getBody().contains("LOGIN_AMBIGUOUS"));

        ResponseEntity<AuthResponse> scoped = rest.postForEntity(
                "/api/v1/auth/login",
                Map.of("email", email, "password", "correct-horse-123", "tenantSlug", slugB),
                AuthResponse.class);
        assertEquals(HttpStatus.OK, scoped.getStatusCode());
        assertNotNull(scoped.getBody());
        assertEquals(slugB, scoped.getBody().user().tenantSlug());
    }

    @Test
    void meNeedsAToken() {
        String slug = uniqueSlug("acme");
        AuthResponse auth = register(slug, "ada@" + slug + ".test");

        ResponseEntity<String> me = get("/api/v1/auth/me", auth.accessToken(), String.class);
        assertEquals(HttpStatus.OK, me.getStatusCode());
        assertNotNull(me.getBody());
        assertTrue(me.getBody().contains("ada@" + slug + ".test"));

        ResponseEntity<String> anonymous = rest.getForEntity("/api/v1/auth/me", String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, anonymous.getStatusCode());
    }

    @Test
    void unlistedAuthPathsAreAuthenticatedByDefault() {
        // The public auth surface is enumerated, not prefixed: an unknown
        // path under /api/v1/auth/** must challenge (401) rather than fall
        // through to a 404 or, worse, a future public-by-accident handler.
        ResponseEntity<String> unknown = rest.getForEntity("/api/v1/auth/no-such-endpoint", String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, unknown.getStatusCode());
        assertNotNull(unknown.getBody());
        assertTrue(unknown.getBody().contains("UNAUTHENTICATED"));
    }

    @Test
    void refreshRotatesAndSpentTokenTriggersTheftResponse() {
        String slug = uniqueSlug("acme");
        AuthResponse auth = register(slug, "ada@" + slug + ".test");

        ResponseEntity<AuthResponse> rotated = rest.postForEntity(
                "/api/v1/auth/refresh", Map.of("refreshToken", auth.refreshToken()), AuthResponse.class);
        assertEquals(HttpStatus.OK, rotated.getStatusCode());
        assertNotNull(rotated.getBody());
        assertNotEquals(auth.refreshToken(), rotated.getBody().refreshToken());

        ResponseEntity<String> replay =
                rest.postForEntity("/api/v1/auth/refresh", Map.of("refreshToken", auth.refreshToken()), String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, replay.getStatusCode());
        assertNotNull(replay.getBody());
        assertTrue(replay.getBody().contains("TOKEN_REUSED"));

        // After theft detection the password still works: a fresh chain starts.
        ResponseEntity<AuthResponse> relogin = rest.postForEntity(
                "/api/v1/auth/login",
                Map.of("email", "ada@" + slug + ".test", "password", "correct-horse-123"),
                AuthResponse.class);
        assertEquals(HttpStatus.OK, relogin.getStatusCode());
    }

    @Test
    void concurrentRefreshOfSameTokenYieldsOneNewChain() throws Exception {
        String slug = uniqueSlug("acme");
        AuthResponse auth = register(slug, "ada@" + slug + ".test");
        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<ResponseEntity<String>> attempt = () -> {
                gate.await(30, TimeUnit.SECONDS);
                return rest.postForEntity(
                        "/api/v1/auth/refresh", Map.of("refreshToken", auth.refreshToken()), String.class);
            };
            Future<ResponseEntity<String>> first = pool.submit(attempt);
            Future<ResponseEntity<String>> second = pool.submit(attempt);
            gate.countDown();

            var statusA = first.get(60, TimeUnit.SECONDS).getStatusCode();
            var statusB = second.get(60, TimeUnit.SECONDS).getStatusCode();
            assertTrue((statusA == HttpStatus.OK && statusB == HttpStatus.UNAUTHORIZED)
                    || (statusA == HttpStatus.UNAUTHORIZED && statusB == HttpStatus.OK));
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void logoutRevokesTheToken() {
        String slug = uniqueSlug("acme");
        AuthResponse auth = register(slug, "ada@" + slug + ".test");

        ResponseEntity<Void> logout = rest.postForEntity(
                "/api/v1/auth/logout", new HttpEntity<>(Map.of("refreshToken", auth.refreshToken())), Void.class);
        assertEquals(HttpStatus.NO_CONTENT, logout.getStatusCode());

        ResponseEntity<String> after =
                rest.postForEntity("/api/v1/auth/refresh", Map.of("refreshToken", auth.refreshToken()), String.class);
        assertEquals(HttpStatus.UNAUTHORIZED, after.getStatusCode());
    }

    @Test
    void malformedJsonIs400Not500() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        ResponseEntity<String> response =
                rest.postForEntity("/api/v1/auth/login", new HttpEntity<>("{not-json", headers), String.class);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().contains("MALFORMED_JSON"));
    }

    private String inviteToken(String adminToken, String email, List<String> roles) {
        ResponseEntity<Map> invited = rest.exchange(
                "/api/v1/invites",
                HttpMethod.POST,
                new HttpEntity<>(Map.of("email", email, "roleNames", roles), bearer(adminToken)),
                Map.class);
        assertEquals(HttpStatus.CREATED, invited.getStatusCode());
        ArgumentCaptor<MailPort.OutgoingMail> sent = ArgumentCaptor.forClass(MailPort.OutgoingMail.class);
        verify(mail, org.mockito.Mockito.atLeastOnce()).send(sent.capture());
        return sent.getAllValues().stream()
                .filter(message -> message.to().equals(email))
                .reduce((first, second) -> second)
                .map(message -> {
                    Matcher matcher = Pattern.compile("invite=([A-Za-z0-9_-]+)").matcher(message.textBody());
                    assertTrue(matcher.find());
                    return matcher.group(1);
                })
                .orElseThrow();
    }

    private AuthResponse register(String tenantSlug, String email) {
        ResponseEntity<AuthResponse> response = rest.postForEntity(
                "/api/v1/auth/register",
                Map.of(
                        "email",
                        email,
                        "password",
                        "correct-horse-123",
                        "tenantSlug",
                        tenantSlug,
                        "tenantName",
                        "Workspace " + tenantSlug),
                AuthResponse.class);
        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        return response.getBody();
    }
}
