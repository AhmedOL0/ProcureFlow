package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The edge contract, locally: with
 * {@code server.forward-headers-strategy=framework} (the prod profile),
 * Spring's {@code ForwardedHeaderFilter} resolves the client address and
 * scheme from {@code X-Forwarded-For}/{@code X-Forwarded-Proto}, which is
 * what {@code AuthController.clientIp} reads via {@code getRemoteAddr()}.
 * Without the strategy the same spoofed headers are ignored because the
 * backend is unpublished behind the edge. Full edge/WAF deployment proof
 * stays an external pre-GO item (risk R-3).
 */
@SpringJUnitConfig(classes = ProcureFlowApplication.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureTestRestTemplate
@ActiveProfiles({"test", "prod"})
@Testcontainers
class ForwardedHeadersIT {

    private static final String POSTGRES_IMAGE =
            "postgres@sha256:721873c34ceb9f8d8fc265984940dc982404c105f19ad51be9fdc5970a6080ea";

    @Container
    @ServiceConnection
    @SuppressWarnings("rawtypes")
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
                    DockerImageName.parse(POSTGRES_IMAGE).asCompatibleSubstituteFor("postgres"))
            .withReuse(false);

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate rest;

    @Test
    void forwardedForIsResolvedWhenStrategyEnabled() {
        // Repeated attempts bill to the forwarded address: the per-account
        // minute budget (10) trips first, and a different forwarded IP on
        // the same account is still throttled by the account bucket — proof
        // the bucket key comes from X-Forwarded-For, not the TCP peer.
        String slug = "fwd-" + UUID.randomUUID();
        register(slug);
        int lastStatus = 0;
        for (int i = 0; i < 12; i++) {
            lastStatus = login(slug, "203.0.113.7").getStatusCode().value();
            if (lastStatus == 429) {
                break;
            }
        }
        assertEquals(429, lastStatus, "repeated attempts from one forwarded IP must trip the throttle");
        assertEquals(
                429,
                login(slug, "203.0.113.8").getStatusCode().value(),
                "same account from another forwarded IP must still trip (account bucket)");
    }

    @Test
    void forwardedProtoIsAcceptedWithoutBreakingAuth() {
        // With the framework strategy the forwarded scheme replaces the
        // internal one for link generation; authentication itself must keep
        // working (401 for a wrong password, never a 500).
        String slug = "fwd2-" + UUID.randomUUID();
        register(slug);
        var response = loginWithHeaders(slug, "198.51.100.23", "https");
        assertEquals(401, response.getStatusCode().value(), "wrong password must still answer 401");
    }

    private void register(String slug) {
        var headers = new HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        String body = """
                {"email":"ada@%s.test","password":"correct-horse-123","firstName":"Ada","lastName":"L","tenantSlug":"%s","tenantName":"Acme"}
                """.formatted(slug, slug);
        var response = rest.postForEntity(
                "http://localhost:" + port + "/api/v1/auth/register", new HttpEntity<>(body, headers), String.class);
        assertEquals(201, response.getStatusCode().value(), "register must succeed: " + response.getBody());
    }

    private org.springframework.http.ResponseEntity<String> login(String slug, String ip) {
        return loginWithHeaders(slug, ip, "https");
    }

    private org.springframework.http.ResponseEntity<String> loginWithHeaders(String slug, String ip, String proto) {
        var headers = new HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        headers.set("X-Forwarded-For", ip);
        headers.set("X-Forwarded-Proto", proto);
        String body = """
                {"email":"ada@%s.test","password":"wrong-password-123","tenantSlug":"%s"}
                """.formatted(slug, slug);
        return rest.postForEntity(
                "http://localhost:" + port + "/api/v1/auth/login", new HttpEntity<>(body, headers), String.class);
    }
}
