package com.procureflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Upgrade path from the last release tag to the current schema. The v0.1.0
 * tag shipped migration head V22 (see {@code git ls-tree v0.1.0}); V23 was
 * added after the tag. A database populated at V22 must reach the current
 * head with its rows intact. Fresh installs are already covered implicitly
 * by every Spring integration boot.
 *
 * <p>Deliberately does not extend {@link AbstractIntegrationTest}: no Spring
 * context is needed, only Flyway against the container. The container is
 * declared here (one static container per IT class) with the same pinned
 * digest as the base class.
 */
@Testcontainers
class FlywayUpgradeIT {

    private static final String POSTGRES_IMAGE =
            "postgres@sha256:721873c34ceb9f8d8fc265984940dc982404c105f19ad51be9fdc5970a6080ea";

    @Container
    @SuppressWarnings("rawtypes")
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
                    DockerImageName.parse(POSTGRES_IMAGE).asCompatibleSubstituteFor("postgres"))
            .withReuse(false);

    @Test
    void populatedDatabaseAtReleaseTagHeadUpgradesToCurrentHead() throws Exception {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .target("22")
                .load()
                .migrate();

        UUID tenantId = UUID.randomUUID();
        try (Connection connection = connect();
                Statement statement = connection.createStatement()) {
            // Version is a VARCHAR column: count rows and probe exact versions instead of max().
            assertEquals("22", scalar(statement, "select count(*) from flyway_schema_history where success"));
            assertEquals(
                    "22",
                    scalar(statement, "select version from flyway_schema_history where success and version = '22'"));
            assertNull(scalar(statement, "select to_regclass('public.audit_outbox')"));
            statement.executeUpdate("insert into tenants (id, name, slug) values ('" + tenantId
                    + "', 'Upgrade Sentinel', 'upgrade-sentinel')");
        }

        var result = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .load()
                .migrate();

        assertEquals(1, result.migrationsExecuted);
        try (Connection connection = connect();
                Statement statement = connection.createStatement()) {
            assertEquals("23", scalar(statement, "select count(*) from flyway_schema_history where success"));
            assertEquals(
                    "23",
                    scalar(statement, "select version from flyway_schema_history where success and version = '23'"));
            assertEquals(
                    "upgrade-sentinel", scalar(statement, "select slug from tenants where id = '" + tenantId + "'"));
            assertEquals("audit_outbox", scalar(statement, "select to_regclass('public.audit_outbox')"));
        }
    }

    private Connection connect() throws Exception {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static String scalar(Statement statement, String sql) throws Exception {
        try (ResultSet rows = statement.executeQuery(sql)) {
            return rows.next() ? rows.getString(1) : null;
        }
    }
}
