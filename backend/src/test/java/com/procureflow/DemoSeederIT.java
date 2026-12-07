package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;

/**
 * The demo contract: one dev-profile boot must seed every surface a
 * walkthrough touches. This test exists because the seed broke twice during
 * the December UI and audit-outbox passes, and a green suite did not notice.
 */
@ActiveProfiles({"test", "dev"})
@TestPropertySource(
        properties =
                "spring.data.mongodb.uri=mongodb://localhost:1/procureflow?serverSelectionTimeoutMS=100&connectTimeoutMS=100")
class DemoSeederIT extends AbstractIntegrationTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = postgresContainer();

    @Autowired
    private JdbcTemplate jdbc;

    private UUID tenantId;

    @BeforeEach
    void demoWorkspaceExists() {
        tenantId = jdbc.queryForObject("select id from tenants where slug = 'demo'", UUID.class);
    }

    @Test
    void seedsEveryDemoSurface() {
        assertEquals(6, count("users"));
        assertEquals(3, count("departments"));
        assertEquals(5, count("suppliers"));
        assertEquals(7, count("budgets"));
        assertEquals(13, count("purchase_requests"));
        assertEquals(5, count("purchase_orders"));
        assertEquals(3, count("invoices"));
        assertEquals(2, count("invites"));
        assertEquals(1, count("approval_delegations"));
        assertEquals(2, count("approval_workflows"));
        assertEquals(3, countSteps());
        assertTrue(count("notifications") >= 20, "the demo inboxes should be populated");
        assertTrue(count("audit_events") >= 40, "the demo trail should show every seeded action");
    }

    @Test
    void seedsEveryOrderAndInvoiceState() {
        assertEquals(1, statusCount("purchase_orders", "DRAFT"));
        assertEquals(1, statusCount("purchase_orders", "SENT"));
        assertEquals(3, statusCount("purchase_orders", "RECEIVED"));
        assertEquals(1, statusCount("invoices", "UNPAID"));
        assertEquals(1, statusCount("invoices", "PARTIAL"));
        assertEquals(1, statusCount("invoices", "PAID"));
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table + " where tenant_id = ?", Integer.class, tenantId);
    }

    private int countSteps() {
        return jdbc.queryForObject(
                "select count(*) from approval_steps s join approval_workflows w on w.id = s.workflow_id"
                        + " where w.tenant_id = ?",
                Integer.class,
                tenantId);
    }

    private int statusCount(String table, String status) {
        return jdbc.queryForObject(
                "select count(*) from " + table + " where tenant_id = ? and status = ?",
                Integer.class,
                tenantId,
                status);
    }
}
