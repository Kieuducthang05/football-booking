package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class FreshDatabaseMigrationTests {

	@Test
	void migrationsCreateTheCurrentSchemaFromScratch() throws Exception {
		try (PostgreSQLContainer postgres = postgres("fresh_fixed_slot_schema")) {
			postgres.start();
			migrate(postgres, null);

			assertCurrentSchema(postgres);
		}
	}

	@Test
	void migrationsUpgradeAnExistingV18DatabaseToTheCurrentSchema() throws Exception {
		try (PostgreSQLContainer postgres = postgres("v18_fixed_slot_upgrade")) {
			postgres.start();
			migrate(postgres, "18");
			assertSuccessfulMigrationCount(postgres, 18);

			migrate(postgres, null);
			assertCurrentSchema(postgres);
		}
	}

	@Test
	void migrationsStillUpgradeAnExistingV14DatabaseToTheCurrentSchema() throws Exception {
		try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")
				.withDatabaseName("fresh_migration_test")
				.withUsername("test")
				.withPassword("test")) {
			postgres.start();
			migrate(postgres, "14");
			assertSuccessfulMigrationCount(postgres, 14);

			migrate(postgres, null);
			assertCurrentSchema(postgres);
			assertThat(tableExists(postgres, "stored_files")).isTrue();
			assertThat(tableExists(postgres, "community_posts")).isTrue();
			assertThat(tableExists(postgres, "chat_messages")).isTrue();
		}
	}

	private PostgreSQLContainer postgres(String databaseName) {
		return new PostgreSQLContainer("postgres:17-alpine")
				.withDatabaseName(databaseName)
				.withUsername("test")
				.withPassword("test");
	}

	private void migrate(PostgreSQLContainer postgres, String target) {
		var configuration = Flyway.configure()
				.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
				.locations("classpath:db/migration");
		if (target != null) {
			configuration.target(target);
		}
		configuration.load().migrate();
	}

	private void assertCurrentSchema(PostgreSQLContainer postgres) throws Exception {
		assertSuccessfulMigrationCount(postgres, 20);
		assertThat(List.of(
				"field_slot_plans",
				"field_slot_plan_days",
				"field_slot_templates",
				"field_slot_overrides"))
				.allMatch(table -> {
					try {
						return tableExists(postgres, table);
					}
					catch (Exception exception) {
						throw new IllegalStateException(exception);
					}
				});
		assertThat(columnExists(postgres, "bookings", "pricing_mode")).isTrue();
		assertThat(columnExists(postgres, "bookings", "slot_template_id")).isTrue();
		assertThat(columnExists(postgres, "bookings", "slot_duration_minutes")).isTrue();
		assertThat(columnExists(postgres, "bookings", "fixed_slot_price")).isTrue();
		assertThat(indexExists(postgres, "ux_bookings_active_fixed_slot")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "google_maps_url")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "source_owner_request_id")).isTrue();
		assertThat(columnExists(postgres, "owner_request_evidences", "stadium_id")).isTrue();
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

	private boolean columnExists(
			PostgreSQLContainer postgres,
			String tableName,
			String columnName) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(),
				postgres.getUsername(),
				postgres.getPassword());
				var statement = connection.prepareStatement("""
						select exists (
						  select 1
						  from information_schema.columns
						  where table_schema = 'public'
						    and table_name = ?
						    and column_name = ?
						)
						""")) {
			statement.setString(1, tableName);
			statement.setString(2, columnName);
			try (var result = statement.executeQuery()) {
				return result.next() && result.getBoolean(1);
			}
		}
	}

	private boolean indexExists(
			PostgreSQLContainer postgres,
			String indexName) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(),
				postgres.getUsername(),
				postgres.getPassword());
				var statement = connection.prepareStatement("""
						select exists (
						  select 1
						  from pg_indexes
						  where schemaname = 'public' and indexname = ?
						)
						""")) {
			statement.setString(1, indexName);
			try (var result = statement.executeQuery()) {
				return result.next() && result.getBoolean(1);
			}
		}
	}
}
