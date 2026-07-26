package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class FreshDatabaseMigrationTests {

	@Test
	void allFlywayMigrationsApplyToAnEmptyPostgresDatabase() throws Exception {
		try (PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine")
				.withDatabaseName("fresh_migration_test")
				.withUsername("test")
				.withPassword("test")) {
			postgres.start();
			Flyway.configure()
					.dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
					.locations("classpath:db/migration")
					.load()
					.migrate();

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(),
					postgres.getUsername(),
					postgres.getPassword());
					var statement = connection.prepareStatement(
							"select count(*) from flyway_schema_history where success")) {
				try (var result = statement.executeQuery()) {
					assertThat(result.next()).isTrue();
					assertThat(result.getInt(1)).isEqualTo(14);
				}
			}
		}
	}
}
