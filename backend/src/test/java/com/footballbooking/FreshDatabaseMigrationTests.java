package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class FreshDatabaseMigrationTests {

	@Test
	void migrationsUpgradeAnExistingV14DatabaseToTheCurrentSchema() throws Exception {
		try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")
				.withDatabaseName("fresh_migration_test")
				.withUsername("test")
				.withPassword("test")) {
			postgres.start();
			Flyway.configure()
					.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
					.locations("classpath:db/migration")
					.target("14")
					.load()
					.migrate();
			assertSuccessfulMigrationCount(postgres, 14);

			Flyway.configure()
					.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
					.locations("classpath:db/migration")
					.load()
					.migrate();
			assertSuccessfulMigrationCount(postgres, 18);
			assertThat(tableExists(postgres, "stored_files")).isTrue();
			assertThat(tableExists(postgres, "community_posts")).isTrue();
			assertThat(tableExists(postgres, "chat_messages")).isTrue();
		}
	}

	private void assertSuccessfulMigrationCount(
			PostgreSQLContainer postgres,
			int expected) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(),
				postgres.getUsername(),
				postgres.getPassword());
				var statement = connection.prepareStatement(
						"select count(*) from flyway_schema_history where success")) {
			try (var result = statement.executeQuery()) {
				assertThat(result.next()).isTrue();
				assertThat(result.getInt(1)).isEqualTo(expected);
			}
		}
	}

	private boolean tableExists(
			PostgreSQLContainer postgres,
			String tableName) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(),
				postgres.getUsername(),
				postgres.getPassword());
				var statement = connection.prepareStatement("""
						select exists (
						  select 1
						  from information_schema.tables
						  where table_schema = 'public' and table_name = ?
						)
						""")) {
			statement.setString(1, tableName);
			try (var result = statement.executeQuery()) {
				return result.next() && result.getBoolean(1);
			}
		}
	}
}
