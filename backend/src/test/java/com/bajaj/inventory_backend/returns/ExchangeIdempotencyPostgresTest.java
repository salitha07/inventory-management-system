package com.bajaj.inventory_backend.returns;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(
        named = "INVENTORY_TEST_POSTGRES_PORT",
        matches = "[0-9]+"
)
class ExchangeIdempotencyPostgresTest {

    private static final long WAIT_SECONDS = 15;
    private static final String IDEMPOTENCY_INDEX =
            "uq_sales_returns_idempotency_key";
    private static final String INSERT_RETURN_SQL =
            "INSERT INTO sales_returns "
                    + "(return_number, sale_id, return_type, status, refund_amount, "
                    + "processed_by, return_date, created_at, idempotency_key, request_hash) "
                    + "VALUES (?, ?, 'REFUND', 'ACCEPTED', 0.00, ?, CURRENT_TIMESTAMP, "
                    + "CURRENT_TIMESTAMP, ?, ?)";

    private static String schema;
    private static boolean schemaCreated;
    private static JdbcTemplate serverJdbc;
    private static JdbcTemplate jdbc;
    private static DataSource schemaDataSource;
    private static Long saleId;
    private static Long processorUserId;

    @BeforeAll
    static void setUpSchema() {
        int port = Integer.parseInt(
                System.getenv("INVENTORY_TEST_POSTGRES_PORT")
        );
        schema = "stage5_idempotency_" +
                UUID.randomUUID().toString().replace("-", "");

        String serverUrl =
                "jdbc:postgresql://127.0.0.1:" + port
                        + "/inventory_jpa_test";

        DataSource serverDataSource = new DriverManagerDataSource(
                serverUrl,
                "inventory_jpa_test",
                ""
        );
        serverJdbc = new JdbcTemplate(serverDataSource);

        try {
            serverJdbc.execute("CREATE SCHEMA \"" + schema + "\"");
            schemaCreated = true;
        } catch (DataAccessException failure) {
            if (isUnavailableOrAuthenticationFailure(failure)) {
                Assumptions.assumeTrue(
                        false,
                        "The configured disposable PostgreSQL instance is unavailable "
                                + "or rejected test authentication"
                );
            }
            throw failure;
        }

        try {
            schemaDataSource = new DriverManagerDataSource(
                    serverUrl + "?currentSchema=" + schema,
                    "inventory_jpa_test",
                    ""
            );
            jdbc = new JdbcTemplate(schemaDataSource);

            Flyway.configure()
                    .dataSource(schemaDataSource)
                    .defaultSchema(schema)
                    .schemas(schema)
                    .locations("classpath:db/migration")
                    .load()
                    .migrate();
            seedTestData();
        } catch (RuntimeException | Error failure) {
            try {
                dropOwnSchema();
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    @AfterAll
    static void cleanUpSchema() {
        dropOwnSchema();
    }

    @Test
    void duplicateIdempotencyKeyViolatesExactPartialUniqueIndex() {
        String key = "KEY-" + uniqueToken();
        insertReturn(newReturnNumber(), key, "a".repeat(64));

        DataIntegrityViolationException violation = assertThrows(
                DataIntegrityViolationException.class,
                () -> insertReturn(newReturnNumber(), key, "b".repeat(64))
        );

        assertExactIdempotencyIndexViolation(violation);
        assertEquals(1L, countReturnsForKey(key));
    }

    @Test
    void permitsNullAndDifferentIdempotencyKeys() {
        String nullKeyReturn1 = newReturnNumber();
        String nullKeyReturn2 = newReturnNumber();
        insertReturn(nullKeyReturn1, null, null);
        insertReturn(nullKeyReturn2, null, null);

        assertEquals(
                2L,
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM sales_returns "
                                + "WHERE idempotency_key IS NULL "
                                + "AND return_number IN (?, ?)",
                        Long.class,
                        nullKeyReturn1,
                        nullKeyReturn2
                )
        );

        String key1 = "KEY-" + uniqueToken();
        String key2 = "KEY-" + uniqueToken();
        insertReturn(newReturnNumber(), key1, "c".repeat(64));
        insertReturn(newReturnNumber(), key2, "d".repeat(64));

        assertEquals(1L, countReturnsForKey(key1));
        assertEquals(1L, countReturnsForKey(key2));
    }

    @Test
    void concurrentSameKeyInsertsCommitOnlyOneRow() throws Exception {
        String key = "KEY-" + uniqueToken();
        String firstReturnNumber = newReturnNumber();
        String secondReturnNumber = newReturnNumber();
        String secondApplicationName = "stage5-idempotency-" + uniqueToken();
        CountDownLatch firstInsertReady = new CountDownLatch(1);
        CountDownLatch secondInsertStarted = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();

        try (Connection firstConnection = schemaDataSource.getConnection()) {
            firstConnection.setAutoCommit(false);
            boolean firstTransactionFinished = false;

            try {
                insertReturn(
                        firstConnection,
                        firstReturnNumber,
                        key,
                        "e".repeat(64)
                );
                firstInsertReady.countDown();

                Future<SQLException> secondInsert = executor.submit(
                        () -> runCompetingInsert(
                                secondReturnNumber,
                                key,
                                "f".repeat(64),
                                secondApplicationName,
                                firstInsertReady,
                                secondInsertStarted
                        )
                );

                assertTrue(
                        secondInsertStarted.await(WAIT_SECONDS, TimeUnit.SECONDS),
                        "Second transaction did not start its insert"
                );
                awaitSecondInsertLock(secondApplicationName);

                firstConnection.commit();
                firstTransactionFinished = true;

                SQLException violation =
                        secondInsert.get(WAIT_SECONDS, TimeUnit.SECONDS);
                assertNotNull(
                        violation,
                        "The second insert unexpectedly committed"
                );
                assertExactIdempotencyIndexViolation(violation);
            } finally {
                if (!firstTransactionFinished) {
                    firstConnection.rollback();
                }
            }
        } finally {
            executor.shutdown();
            if (!executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS)) {
                executor.shutdownNow();
                assertTrue(
                        executor.awaitTermination(WAIT_SECONDS, TimeUnit.SECONDS),
                        "Concurrent insert worker did not terminate"
                );
            }
        }

        assertEquals(1L, countReturnsForKey(key));
    }

    private static SQLException runCompetingInsert(
            String returnNumber,
            String key,
            String requestHash,
            String applicationName,
            CountDownLatch firstInsertReady,
            CountDownLatch secondInsertStarted
    ) throws Exception {
        try (Connection connection = schemaDataSource.getConnection()) {
            connection.setAutoCommit(false);
            boolean transactionFinished = false;

            try {
                setApplicationName(connection, applicationName);
                assertTrue(
                        firstInsertReady.await(WAIT_SECONDS, TimeUnit.SECONDS),
                        "First transaction did not insert its row"
                );
                secondInsertStarted.countDown();

                try {
                    insertReturn(connection, returnNumber, key, requestHash);
                    connection.commit();
                    transactionFinished = true;
                    return null;
                } catch (SQLException failure) {
                    connection.rollback();
                    transactionFinished = true;
                    return failure;
                }
            } finally {
                if (!transactionFinished) {
                    connection.rollback();
                }
            }
        }
    }

    private static void awaitSecondInsertLock(String applicationName) {
        long deadline = System.nanoTime()
                + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (System.nanoTime() < deadline) {
            Boolean waiting = jdbc.queryForObject(
                    "SELECT EXISTS ("
                            + "SELECT 1 FROM pg_stat_activity "
                            + "WHERE application_name = ? "
                            + "AND state = 'active' "
                            + "AND wait_event_type = 'Lock' "
                            + "AND query LIKE 'INSERT INTO sales_returns%'"
                            + ")",
                    Boolean.class,
                    applicationName
            );
            if (Boolean.TRUE.equals(waiting)) {
                return;
            }
            Thread.yield();
        }
        fail("Second insert did not wait on PostgreSQL's unique-key lock");
    }

    private static void setApplicationName(
            Connection connection,
            String applicationName
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT set_config('application_name', ?, false)"
        )) {
            statement.setString(1, applicationName);
            statement.execute();
        }
    }

    private static void seedTestData() {
        String token = uniqueToken();
        Long cashierRoleId = jdbc.queryForObject(
                "SELECT id FROM roles WHERE name = ?",
                Long.class,
                "CASHIER"
        );

        String email = "stage5-idempotency-" + token + "@example.test";
        jdbc.update(
                "INSERT INTO users (full_name, email, password_hash, role_id) "
                        + "VALUES (?, ?, ?, ?)",
                "Stage 5 Idempotency Test",
                email,
                "test-only-password-hash",
                cashierRoleId
        );
        processorUserId = jdbc.queryForObject(
                "SELECT id FROM users WHERE email = ?",
                Long.class,
                email
        );

        String categoryName = "Stage 5 Idempotency " + token;
        jdbc.update(
                "INSERT INTO categories (category_name, description) VALUES (?, ?)",
                categoryName,
                "Isolated Stage 5 PostgreSQL test fixture"
        );
        Long categoryId = jdbc.queryForObject(
                "SELECT id FROM categories WHERE category_name = ?",
                Long.class,
                categoryName
        );

        String productCode = "S5P-" + token;
        jdbc.update(
                "INSERT INTO products "
                        + "(product_code, product_name, description, category_id, "
                        + "cost_price, selling_price) "
                        + "VALUES (?, ?, ?, ?, 50.00, 100.00)",
                productCode,
                "Stage 5 Idempotency Product " + token,
                "Isolated Stage 5 PostgreSQL test fixture",
                categoryId
        );
        Long productId = jdbc.queryForObject(
                "SELECT id FROM products WHERE product_code = ?",
                Long.class,
                productCode
        );

        String saleNumber = "S5-" + token.substring(0, 20);
        jdbc.update(
                "INSERT INTO sales "
                        + "(sale_number, customer_id, sale_date, status, subtotal, "
                        + "discount, total, payment_method, created_by, amount_tendered, "
                        + "change_due, payment_reference, is_exchange_replacement) "
                        + "VALUES (?, NULL, CURRENT_TIMESTAMP, 'COMPLETED', "
                        + "100.00, 0.00, 100.00, 'CASH', ?, 120.00, 20.00, NULL, FALSE)",
                saleNumber,
                processorUserId
        );
        saleId = jdbc.queryForObject(
                "SELECT id FROM sales WHERE sale_number = ?",
                Long.class,
                saleNumber
        );
        jdbc.update(
                "INSERT INTO sale_items "
                        + "(sale_id, product_id, quantity, unit_selling_price, "
                        + "unit_cost_snapshot, line_total) "
                        + "VALUES (?, ?, 1, 100.00, 50.00, 100.00)",
                saleId,
                productId
        );
    }

    private static void insertReturn(
            String returnNumber,
            String idempotencyKey,
            String requestHash
    ) {
        jdbc.update(
                INSERT_RETURN_SQL,
                returnNumber,
                saleId,
                processorUserId,
                idempotencyKey,
                requestHash
        );
    }

    private static void insertReturn(
            Connection connection,
            String returnNumber,
            String idempotencyKey,
            String requestHash
    ) throws SQLException {
        try (PreparedStatement statement =
                     connection.prepareStatement(INSERT_RETURN_SQL)) {
            statement.setString(1, returnNumber);
            statement.setLong(2, saleId);
            statement.setLong(3, processorUserId);
            statement.setString(4, idempotencyKey);
            statement.setString(5, requestHash);
            statement.executeUpdate();
        }
    }

    private static void assertExactIdempotencyIndexViolation(Throwable failure) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SQLException sqlException
                    && "23505".equals(sqlException.getSQLState())
                    && sqlException.getMessage() != null
                    && sqlException.getMessage().contains(IDEMPOTENCY_INDEX)) {
                return;
            }
            current = current.getCause();
        }
        fail("Expected SQLState 23505 for " + IDEMPOTENCY_INDEX);
    }

    private static long countReturnsForKey(String key) {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM sales_returns WHERE idempotency_key = ?",
                Long.class,
                key
        );
    }

    private static String newReturnNumber() {
        return "R" + uniqueToken().substring(0, 31);
    }

    private static String uniqueToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private static boolean isUnavailableOrAuthenticationFailure(
            Throwable failure
    ) {
        Throwable current = failure;
        while (current != null) {
            if (current instanceof SQLException sqlException) {
                String state = sqlException.getSQLState();
                if (state != null
                        && (state.startsWith("08")
                        || "28P01".equals(state)
                        || "28000".equals(state))) {
                    return true;
                }
            }
            if (current instanceof ConnectException
                    || current instanceof NoRouteToHostException
                    || current instanceof SocketTimeoutException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static void dropOwnSchema() {
        if (schemaCreated && serverJdbc != null) {
            serverJdbc.execute("DROP SCHEMA \"" + schema + "\" CASCADE");
            schemaCreated = false;
        }
    }
}
