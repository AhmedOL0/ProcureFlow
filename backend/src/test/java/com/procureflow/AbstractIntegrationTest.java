package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.procureflow.identity.api.AuthResponse;
import com.procureflow.identity.api.UserResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Shared integration-test bootstrap: random web port, test profile, HTTP
 * helpers. NOTE: the PostgreSQL container is intentionally NOT declared here.
 * A static @Container inherited from a parent is started once and stopped
 * after the first subclass finishes, leaving later subclasses pointed at a
 * dead port — each concrete test class declares its own static container.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles("test")
@Testcontainers
public abstract class AbstractIntegrationTest {

    /**
     * Digest-pinned Postgres for every suite. A digest (unlike a floating
     * tag) makes Testcontainers skip the remote freshness check and use the
     * runner cache, so CI no longer burns 13 Hub lookups per run — the
     * failure mode that killed a full green suite on a Hub hiccup. Bump the
     * digest deliberately when a new alpine rebuild is wanted.
     */
    protected static final String POSTGRES_IMAGE =
            "postgres@sha256:721873c34ceb9f8d8fc265984940dc982404c105f19ad51be9fdc5970a6080ea";

    /**
     * One container per test class (see the class javadoc), all from the
     * pinned digest above. The explicit substitute declaration is required
     * because Testcontainers rejects digest-pinned names otherwise.
     */
    protected static org.testcontainers.postgresql.PostgreSQLContainer postgresContainer() {
        return new org.testcontainers.postgresql.PostgreSQLContainer(
                org.testcontainers.utility.DockerImageName.parse(POSTGRES_IMAGE).asCompatibleSubstituteFor("postgres"));
    }

    @Autowired
    protected TestRestTemplate rest;

    protected static String uniqueSlug(String prefix) {
        return (prefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8)).toLowerCase();
    }

    /**
     * Asserts the shared error contract: status, machine-readable code and a
     * non-blank message and traceId. Negative paths must never be status-only.
     */
    @SuppressWarnings("unchecked")
    protected void assertErrorEnvelope(ResponseEntity<?> response, HttpStatus status, String expectedCode) {
        assertEquals(status, response.getStatusCode(), "status");
        assertNotNull(response.getBody(), "error body");
        Map<String, Object> body = (Map<String, Object>) response.getBody();
        assertEquals(expectedCode, body.get("code"), "error code");
        assertNotNull(body.get("message"), "error message");
        assertFalse(body.get("message").toString().isBlank(), "error message must not be blank");
        assertNotNull(body.get("traceId"), "error traceId");
        assertFalse(body.get("traceId").toString().isBlank(), "error traceId must not be blank");
        assertFalse(body.toString().contains("Exception"), "error body must not leak exception types: " + body);
    }

    protected HttpHeaders bearer(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        return headers;
    }

    protected <T> ResponseEntity<T> get(String url, String accessToken, Class<T> type) {
        return rest.exchange(url, HttpMethod.GET, new HttpEntity<>(bearer(accessToken)), type);
    }

    /**
     * Creates a MEMBER in the admin's tenant through the admin API and
     * returns that member's access token. Tests that need a requester
     * distinct from the approver (the four-eyes rule) use this instead of
     * making the admin approve their own request.
     */
    protected String memberToken(String adminAccessToken) {
        String email = "member-" + UUID.randomUUID().toString().substring(0, 8) + "@audit.test";
        ResponseEntity<UserResponse> created = rest.exchange(
                "/api/v1/users",
                HttpMethod.POST,
                new HttpEntity<>(
                        Map.of("email", email, "password", "correct-horse-123", "roleNames", List.of("MEMBER")),
                        bearer(adminAccessToken)),
                UserResponse.class);
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        assertNotNull(created.getBody());
        String tenantSlug = created.getBody().tenantSlug();
        assertNotNull(tenantSlug);

        ResponseEntity<AuthResponse> login = rest.postForEntity(
                "/api/v1/auth/login",
                Map.of("email", email, "password", "correct-horse-123", "tenantSlug", tenantSlug),
                AuthResponse.class);
        assertEquals(HttpStatus.OK, login.getStatusCode());
        assertNotNull(login.getBody());
        assertNotNull(login.getBody().accessToken());
        return login.getBody().accessToken();
    }
}
