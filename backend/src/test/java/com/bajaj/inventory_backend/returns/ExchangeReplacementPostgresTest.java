package com.bajaj.inventory_backend.returns;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

@EnabledIfEnvironmentVariable(
        named = "INVENTORY_TEST_POSTGRES_PORT",
        matches = "[0-9]+"
)
class ExchangeReplacementPostgresTest {

    private static String schema;
    private static JdbcTemplate jdbc;

    @BeforeAll
    static void setUpSchema() {
        int port = Integer.parseInt(
                System.getenv("INVENTORY_TEST_POSTGRES_PORT")
        );
        schema = "stage5_replacement_" +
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
    void rejectsExchangeSaleWithNullPaymentMethodAndCashFields() {
        assertThrows(
                org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update(
                        "INSERT INTO sales "
                                + "(sale_number,customer_id,sale_date,status,subtotal,"
                                + "discount,total,payment_method,amount_tendered,"
                                + "change_due,payment_reference,created_by,"
                                + "is_exchange_replacement,created_at,updated_at) "
                                + "VALUES ('EXCHANGE-BAD-CASH',NULL,CURRENT_TIMESTAMP,"
                                + "'COMPLETED',500.00,0.00,500.00,NULL,"
                                + "500.00,0.00,NULL,"
                                + "(SELECT id FROM users LIMIT 1),TRUE,"
                                + "CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)"
                )
        );
    }

    @Test
    void acceptsExchangeReplacementWithNullPayment() {
        jdbc.update(
                "INSERT INTO sales "
                        + "(sale_number,customer_id,sale_date,status,subtotal,"
                        + "discount,total,payment_method,amount_tendered,"
                        + "change_due,payment_reference,created_by,"
                        + "is_exchange_replacement,created_at,updated_at) "
                        + "VALUES ('EXCHANGE-ZERO',NULL,CURRENT_TIMESTAMP,"
                        + "'COMPLETED',500.00,0.00,500.00,NULL,"
                        + "NULL,NULL,NULL,"
                        + "(SELECT id FROM users LIMIT 1),TRUE,"
                        + "CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)"
        );
    }
}
