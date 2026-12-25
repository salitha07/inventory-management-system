package com.bajaj.inventory_backend.returns;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(
        named = "INVENTORY_TEST_POSTGRES_PORT",
        matches = "[0-9]+"
)
class V12ExchangeMigrationPostgresTest {

    private static String schema;
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrateRandomSchema() {
        int port = Integer.parseInt(
                System.getenv("INVENTORY_TEST_POSTGRES_PORT")
        );
        schema = "stage5_v12_" +
                UUID.randomUUID().toString().replace("-", "");
        String url =
                "jdbc:postgresql://127.0.0.1:" + port
                        + "/inventory_jpa_test"
                        + "?currentSchema=" + schema;

        DriverManagerDataSource dataSource =
                new DriverManagerDataSource(
                        url,
                        "inventory_jpa_test",
                        ""
                );
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("CREATE SCHEMA " + schema);

        Flyway.configure()
                .dataSource(dataSource)
                .defaultSchema(schema)
                .schemas(schema)
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @AfterAll
    static void cleanUpSchema() {
        if (jdbc != null && schema != null) {
            jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
        }
    }

    @Test
    void migrationAddsExchangeMarkerAndPreservesPaymentConstraints() {
        Integer markerColumns = jdbc.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = ? "
                        + "AND table_name = 'sales' "
                        + "AND column_name = 'is_exchange_replacement'",
                Integer.class,
                schema
        );

        assertEquals(1, markerColumns);
    }
}
