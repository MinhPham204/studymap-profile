package com.techmap.profileservice.service.invitation;

import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class InvitationAdvisoryLockConcurrencyTest {
  @Container
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

  @Test
  void serializesConcurrentInvitesForTheSameNormalizedEmail() throws Exception {
    String normalizedEmail = " Person@Example.com ".trim().toLowerCase(Locale.ROOT);
    try (Connection first = connect(); Statement setup = first.createStatement()) {
      first.setAutoCommit(false);
      setup.execute("CREATE TABLE IF NOT EXISTS invitation_lock_test (email TEXT PRIMARY KEY)");
      setup.execute("TRUNCATE TABLE invitation_lock_test");
      acquireEmailLock(first, normalizedEmail);

      CompletableFuture<Boolean> secondAttempt = CompletableFuture.supplyAsync(() -> {
        try (Connection second = connect()) {
          second.setAutoCommit(false);
          acquireEmailLock(second, normalizedEmail);
          boolean exists;
          try (PreparedStatement query = second.prepareStatement(
              "SELECT EXISTS (SELECT 1 FROM invitation_lock_test WHERE email = ?)")) {
            query.setString(1, normalizedEmail);
            try (ResultSet result = query.executeQuery()) { result.next(); exists = result.getBoolean(1); }
          }
          if (!exists) {
            try (PreparedStatement insert = second.prepareStatement("INSERT INTO invitation_lock_test(email) VALUES (?)")) {
              insert.setString(1, normalizedEmail);
              insert.executeUpdate();
            }
          }
          second.commit();
          return !exists;
        } catch (Exception failure) {
          throw new IllegalStateException(failure);
        }
      });

      long waitDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
      boolean isWaiting = false;
      while (System.nanoTime() < waitDeadline && !isWaiting) {
        try (Connection observer = connect(); Statement query = observer.createStatement();
             ResultSet result = query.executeQuery("SELECT COUNT(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted")) {
          result.next();
          isWaiting = result.getInt(1) > 0;
        }
        if (!isWaiting) Thread.sleep(25);
      }
      assertThat(isWaiting).isTrue();

      try (PreparedStatement insert = first.prepareStatement("INSERT INTO invitation_lock_test(email) VALUES (?)")) {
        insert.setString(1, normalizedEmail);
        insert.executeUpdate();
      }
      first.commit();
      assertThat(secondAttempt.get(5, TimeUnit.SECONDS)).isFalse();
    }

    try (Connection verify = connect(); Statement query = verify.createStatement();
         ResultSet result = query.executeQuery("SELECT COUNT(*) FROM invitation_lock_test")) {
      result.next();
      assertThat(result.getInt(1)).isEqualTo(1);
    }
  }

  private Connection connect() throws Exception {
    return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
  }

  private void acquireEmailLock(Connection connection, String email) throws Exception {
    try (PreparedStatement lock = connection.prepareStatement(
        "SELECT pg_advisory_xact_lock(hashtextextended(?, 0))")) {
      lock.setString(1, email);
      lock.execute();
    }
  }
}
