package com.techmap.profileservice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Properties;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "ADMIN_P0_TEST_JDBC_URL", matches = "jdbc:postgresql:.*")
class AdminAccountLifecyclePostgresTest {
    private Connection connection() throws Exception {
        Properties properties = new Properties();
        properties.setProperty("user", System.getenv("ADMIN_P0_TEST_JDBC_USER"));
        properties.setProperty("password", System.getenv("ADMIN_P0_TEST_JDBC_PASSWORD"));
        properties.setProperty("options", "-c TimeZone=UTC");
        return DriverManager.getConnection(System.getenv("ADMIN_P0_TEST_JDBC_URL"), properties);
    }

    @Test
    void auditMigrationPersistsAppendOnlyLifecycleData() throws Exception {
        String migration = Files.readString(Path.of("src/main/resources/db/postgres/migrations/V20261107_01__admin_account_audit.sql"));
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            for (String sql : migration.split(";")) {
                if (!sql.isBlank()) statement.execute(sql);
            }
            statement.executeUpdate("DELETE FROM public.admin_account_audit WHERE id='admin-p0-persistence-test'");
            statement.executeUpdate("INSERT INTO public.admin_account_audit "
                    + "(id, actor_user_id, target_user_id, action, previous_status, resulting_status, outcome, created_at) "
                    + "VALUES ('admin-p0-persistence-test', 'admin-test', 'user-test', 'DEACTIVATE', 'ACTIVE', 'REMOVED', 'SUCCESS', CURRENT_TIMESTAMP)");
            try (ResultSet row = statement.executeQuery("SELECT actor_user_id, target_user_id, previous_status, resulting_status, outcome "
                    + "FROM public.admin_account_audit WHERE id='admin-p0-persistence-test'")) {
                assertTrue(row.next());
                assertEquals("admin-test", row.getString("actor_user_id"));
                assertEquals("user-test", row.getString("target_user_id"));
                assertEquals("ACTIVE", row.getString("previous_status"));
                assertEquals("REMOVED", row.getString("resulting_status"));
                assertEquals("SUCCESS", row.getString("outcome"));
            } finally {
                statement.executeUpdate("DELETE FROM public.admin_account_audit WHERE id='admin-p0-persistence-test'");
            }
        }
    }

    @Test
    void advisoryLockSerializesConcurrentLastAdministratorChecks() throws Exception {
        String table = "admin_p0_lock_test_users";
        try (Connection setup = connection(); Statement statement = setup.createStatement()) {
            statement.execute("CREATE TABLE IF NOT EXISTS " + table + " (user_id varchar(80) primary key, role smallint not null, status smallint not null)");
            statement.executeUpdate("DELETE FROM " + table);
            statement.executeUpdate("INSERT INTO " + table + " VALUES ('admin-one', 2, 0), ('admin-two', 2, 0)");
        }

        CountDownLatch firstHasLock = new CountDownLatch(1);
        CountDownLatch secondAtLock = new CountDownLatch(1);
        CountDownLatch allowFirstCommit = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(() -> {
                try (Connection connection = connection()) {
                    connection.setAutoCommit(false);
                    try (Statement statement = connection.createStatement()) {
                        statement.executeQuery("SELECT pg_advisory_xact_lock(719304821)").close();
                        int before = countActiveAdmins(statement, table);
                        statement.executeUpdate("UPDATE " + table + " SET status=1 WHERE user_id='admin-one'");
                        firstHasLock.countDown();
                        assertTrue(allowFirstCommit.await(3, TimeUnit.SECONDS));
                        connection.commit();
                        return before;
                    }
                }
            });
            var second = pool.submit(() -> {
                assertTrue(firstHasLock.await(3, TimeUnit.SECONDS));
                try (Connection connection = connection()) {
                    connection.setAutoCommit(false);
                    try (Statement statement = connection.createStatement()) {
                        secondAtLock.countDown();
                        statement.executeQuery("SELECT pg_advisory_xact_lock(719304821)").close();
                        int afterFirstCommit = countActiveAdmins(statement, table);
                        connection.commit();
                        return afterFirstCommit;
                    }
                }
            });

            assertTrue(firstHasLock.await(3, TimeUnit.SECONDS));
            assertTrue(secondAtLock.await(3, TimeUnit.SECONDS));
            Thread.sleep(100);
            allowFirstCommit.countDown();
            assertEquals(2, first.get(4, TimeUnit.SECONDS));
            assertEquals(1, second.get(4, TimeUnit.SECONDS));
        } finally {
            allowFirstCommit.countDown();
            pool.shutdownNow();
            try (Connection cleanup = connection(); Statement statement = cleanup.createStatement()) {
                statement.executeUpdate("DELETE FROM " + table);
                statement.execute("DROP TABLE IF EXISTS " + table);
            }
        }
    }

    private int countActiveAdmins(Statement statement, String table) throws Exception {
        try (ResultSet count = statement.executeQuery("SELECT COUNT(*) FROM " + table + " WHERE role=2 AND status=0")) {
            assertTrue(count.next());
            return count.getInt(1);
        }
    }
}
