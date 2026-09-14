package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

	@Test
	void migrationRenamesV20DataWithoutLosingApplicationLinksOrFilePurpose() throws Exception {
		try (PostgreSQLContainer postgres = postgres("v20_stadium_application_data_upgrade")) {
			postgres.start();
			migrate(postgres, "20");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO users (id, email, password_hash, full_name, role, status)
						VALUES (7001, 'legacy-owner@example.com', 'hash', 'Legacy Owner', 'OWNER', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO owner_requests (
						    id, user_id, business_name, contact_phone,
						    verification_documents, status, address_line, ward, city, google_maps_url)
						VALUES (
						    7101, 7001, 'Legacy Location', '+84901234567',
						    '["https://files.example.com/license.pdf"]'::jsonb,
						    'PENDING', '10 Legacy Street', 'Legacy Ward', 'Ha Noi',
						    'https://maps.google.com/?q=legacy')
						""");
				statement.executeUpdate("""
						INSERT INTO stadiums (
						    id, owner_id, name, address, district, city, phone, status,
						    source_owner_request_id)
						VALUES (
						    7201, 7001, 'Legacy Stadium', '10 Legacy Street', 'Legacy District',
						    'Ha Noi', '+84901234567', 'ACTIVE', 7101)
						""");
				statement.executeUpdate("""
						INSERT INTO notifications (
						    id, user_id, type, title, message, reference_type, reference_id)
						VALUES (
						    7301, 7001, 'OWNER_REQUEST_SUBMITTED', 'Legacy application',
						    'Legacy application submitted', 'OWNER_REQUEST', 7101)
						""");
				statement.executeUpdate("""
						INSERT INTO stored_files (
						    id, uploaded_by, purpose, status, original_file_name, content_type,
						    file_size, storage_key, checksum_sha256, expires_at)
						VALUES (
						    7401, 7001, 'OWNER_EVIDENCE', 'TEMPORARY', 'legacy.pdf',
						    'application/pdf', 100, 'legacy/evidence.pdf', REPEAT('a', 64),
						    CURRENT_TIMESTAMP + INTERVAL '1 day')
						""");
			}

			migrate(postgres, null);

			assertThat(queryScalar(postgres,
					"SELECT business_name FROM stadium_applications WHERE id = 7101"))
					.isEqualTo("Legacy Location");
			assertThat(queryScalar(postgres,
					"SELECT source_application_id::text FROM stadiums WHERE id = 7201"))
					.isEqualTo("7101");
			assertThat(queryScalar(postgres,
					"SELECT type || ':' || reference_type FROM notifications WHERE id = 7301"))
					.isEqualTo("STADIUM_APPLICATION_SUBMITTED:STADIUM_APPLICATION");
			assertThat(queryScalar(postgres,
					"SELECT purpose FROM stored_files WHERE id = 7401"))
					.isEqualTo("STADIUM_APPLICATION_EVIDENCE");
		}
	}

	@Test
	void migrationBackfillsOnlyExactHistoricalVndAndNeverFabricatesPolicyOrCurrentPrice()
			throws Exception {
		try (PostgreSQLContainer postgres = postgres("v25_booking_snapshot_upgrade")) {
			postgres.start();
			migrate(postgres, "25");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO users (id, email, password_hash, full_name, role, status)
						VALUES
						  (8001, 'snapshot-owner@example.com', 'hash', 'Snapshot Owner', 'OWNER', 'ACTIVE'),
						  (8002, 'snapshot-customer@example.com', 'hash', 'Snapshot Customer', 'CUSTOMER', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO stadiums (id, owner_id, name, address, city, phone, status)
						VALUES (8101, 8001, 'Snapshot Stadium', '1 Historical Street',
						        'Ho Chi Minh City', '+84901234567', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO fields (id, stadium_id, name, field_type, status)
						VALUES (8201, 8101, 'Snapshot Field', 'FIVE_A_SIDE', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO field_prices (
						    field_id, day_of_week, start_time, end_time, price_per_hour,
						    effective_from, status)
						VALUES (8201, 'MONDAY', '08:00', '12:00', 999999,
						        DATE '2026-01-01', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone, pricing_mode)
						VALUES
						  (8301, 'BK-SNAPSHOT-EXACT', 8002, 8201, DATE '2026-02-02',
						   '08:00', '09:30', 120000, 180000, 'COMPLETED',
						   'Snapshot Customer', '+84901234567', 'HOURLY_LEGACY'),
						  (8302, 'BK-SNAPSHOT-FRACTIONAL', 8002, 8201, DATE '2026-02-02',
						   '10:00', '11:00', 100000, 100000.50, 'COMPLETED',
						   'Snapshot Customer', '+84901234567', 'HOURLY_LEGACY')
						""");
			}

			migrate(postgres, null);

			assertThat(queryScalar(postgres, """
					SELECT booking_price_amount || ':' || gross_amount || ':' || snapshot_currency
					       || ':' || financial_snapshot_provenance
					FROM bookings WHERE id = 8301
					"""))
					.isEqualTo("180000:180000:VND:LEGACY_EXACT");
			assertThat(queryScalar(postgres, """
					SELECT cancellation_policy_snapshot_provenance
					FROM bookings WHERE id = 8301
					"""))
					.isEqualTo("LEGACY_UNKNOWN");
			assertThat(queryScalar(postgres, """
					SELECT financial_snapshot_provenance || ':' || total_price
					FROM bookings WHERE id = 8302
					"""))
					.isEqualTo("LEGACY_UNKNOWN:100000.50");
			assertThat(queryScalar(postgres, """
					SELECT booking_price_amount::text FROM bookings WHERE id = 8302
					"""))
					.isNull();

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
				assertThatThrownBy(() -> {
					try (var statement = connection.createStatement()) {
						statement.executeUpdate(
								"UPDATE bookings SET gross_amount = 999999 WHERE id = 8301");
					}
				})
						.hasMessageContaining("booking snapshot columns are immutable");
			}
		}
	}

	@Test
	void migrationBackfillsOnlyDeterministicCanonicalTimesAndPreservesUnknownLegacyRows()
			throws Exception {
		try (PostgreSQLContainer postgres = postgres("v26_booking_time_upgrade")) {
			postgres.start();
			migrate(postgres, "26");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO users (id, email, password_hash, full_name, role, status)
						VALUES
						  (9001, 'time-owner@example.com', 'hash', 'Time Owner', 'OWNER', 'ACTIVE'),
						  (9002, 'time-customer@example.com', 'hash', 'Time Customer', 'CUSTOMER', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO stadiums (id, owner_id, name, address, city, phone, status)
						VALUES (9101, 9001, 'Time Stadium', '1 Time Street',
						        'Ho Chi Minh City', '+84901234567', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO fields (id, stadium_id, name, field_type, status)
						VALUES (9201, 9101, 'Time Field', 'FIVE_A_SIDE', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone, pricing_mode, created_at, updated_at)
						VALUES (9301, 'BK-TIME-EXACT', 9002, 9201, DATE '2026-08-01',
						        TIME '18:00', TIME '19:00', 100000, 100000, 'COMPLETED',
						        'Time Customer', '+84901234567', 'HOURLY_LEGACY',
						        TIMESTAMPTZ '2026-07-01 03:04:05Z', TIMESTAMPTZ '2026-08-02 03:04:05Z')
						""");
				statement.executeUpdate("""
						INSERT INTO booking_status_history (
						    booking_id, old_status, new_status, changed_by, created_at)
						VALUES (9301, 'CONFIRMED', 'COMPLETED', 9001,
						        TIMESTAMPTZ '2026-08-01 12:34:56Z')
						""");

				// Simulate a pre-constraint legacy row whose local range cannot be trusted.
				statement.executeUpdate("ALTER TABLE bookings DROP CONSTRAINT ck_bookings_time_range");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone, pricing_mode)
						VALUES (9302, 'BK-TIME-UNKNOWN', 9002, 9201, DATE '2026-08-01',
						        TIME '19:00', TIME '18:00', 100000, 100000, 'CONFIRMED',
						        'Time Customer', '+84901234567', 'HOURLY_LEGACY')
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone, pricing_mode)
						VALUES (9303, 'BK-TIME-AMBIGUOUS', 9002, 9201, DATE '1975-06-12',
						        TIME '23:30', TIME '23:45', 100000, 100000, 'CONFIRMED',
						        'Time Customer', '+84901234567', 'HOURLY_LEGACY')
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone, pricing_mode, created_at, updated_at)
						VALUES (9304, 'BK-TIME-PENDING-PAYMENT', 9002, 9201, DATE '2026-08-02',
						        TIME '18:00', TIME '19:00', 100000, 100000, 'PENDING_PAYMENT',
						        'Time Customer', '+84901234567', 'HOURLY_LEGACY',
						        TIMESTAMPTZ '2026-08-01 01:02:03Z', TIMESTAMPTZ '2026-08-01 01:02:03Z')
						""");
			}

			migrate(postgres, null);

			assertThat(queryScalar(postgres, """
					SELECT to_char(start_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS')
					       || '/' || to_char(end_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS')
					FROM bookings WHERE id = 9301
					"""))
					.isEqualTo("2026-08-01T11:00:00/2026-08-01T12:00:00");
			assertThat(queryScalar(postgres, """
					SELECT temporal_snapshot_provenance || ':'
					       || temporal_snapshot_derivation_rule || ':'
					       || temporal_snapshot_derivation_version
					FROM bookings WHERE id = 9301
					"""))
					.isEqualTo("LEGACY_DERIVED_EXACT:BOOKING_LOCAL_DATE_TIME_ASIA_HO_CHI_MINH_V1:1");
			assertThat(queryScalar(postgres, """
					SELECT to_char(completed_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS')
					FROM bookings WHERE id = 9301
					"""))
					.isEqualTo("2026-08-01T12:34:56");
			assertThat(queryScalar(postgres,
					"SELECT temporal_snapshot_provenance FROM bookings WHERE id = 9302"))
					.isEqualTo("LEGACY_UNKNOWN");
			assertThat(queryScalar(postgres,
					"SELECT start_at::text FROM bookings WHERE id = 9302"))
					.isNull();
			assertThat(queryScalar(postgres,
					"SELECT start_time::text || '/' || end_time::text FROM bookings WHERE id = 9302"))
					.isEqualTo("19:00:00/18:00:00");
			assertThat(queryScalar(postgres, """
					SELECT temporal_snapshot_provenance || ':' || (start_at IS NULL)::text
					FROM bookings WHERE id = 9303
					"""))
					.isEqualTo("LEGACY_UNKNOWN:true");
			assertThat(queryScalar(postgres, """
					SELECT to_char(expires_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS')
					FROM bookings WHERE id = 9304
					"""))
					.isEqualTo("2026-08-01T01:12:03");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
				assertThatThrownBy(() -> {
					try (var statement = connection.createStatement()) {
						statement.executeUpdate(
								"UPDATE bookings SET start_at = start_at + INTERVAL '1 minute' WHERE id = 9301");
					}
				})
						.hasMessageContaining("booking canonical temporal snapshot is immutable");
			}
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
		assertSuccessfulMigrationCount(postgres, 28);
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
		assertThat(columnExists(postgres, "bookings", "booking_price_amount")).isTrue();
		assertThat(columnExists(postgres, "bookings", "gross_amount")).isTrue();
		assertThat(columnExists(postgres, "bookings", "snapshot_currency")).isTrue();
		assertThat(columnExists(postgres, "bookings", "financial_snapshot_provenance")).isTrue();
		assertThat(columnExists(postgres, "bookings", "start_at")).isTrue();
		assertThat(columnExists(postgres, "bookings", "end_at")).isTrue();
		assertThat(columnExists(postgres, "bookings", "expires_at")).isTrue();
		assertThat(columnExists(postgres, "bookings", "completed_at")).isTrue();
		assertThat(columnExists(postgres, "bookings", "cancelled_at")).isTrue();
		assertThat(columnExists(postgres, "bookings", "temporal_snapshot_provenance")).isTrue();
		assertThat(columnExists(
				postgres,
				"bookings",
				"cancellation_policy_snapshot_provenance")).isTrue();
		assertThat(tableExists(postgres, "booking_cancellation_policy_snapshot_tiers")).isTrue();
		assertThat(indexExists(postgres, "ux_bookings_active_fixed_slot")).isTrue();
		assertThat(indexExists(postgres, "idx_bookings_field_start_end")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "google_maps_url")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "source_application_id")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "cover_image_file_id")).isTrue();
		assertThat(indexExists(postgres, "idx_stadiums_cover_image_file_id")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "diagram_image_file_id")).isTrue();
		assertThat(indexExists(postgres, "idx_stadiums_diagram_image_file_id")).isTrue();
		assertThat(columnExists(postgres, "stadiums", "latitude")).isFalse();
		assertThat(columnExists(postgres, "stadiums", "longitude")).isFalse();
		assertThat(tableExists(postgres, "stadium_applications")).isTrue();
		assertThat(columnExists(postgres, "stadium_application_evidences", "application_id")).isTrue();
		assertThat(columnExists(postgres, "stadium_application_evidences", "stadium_id")).isTrue();
		assertThat(indexExists(postgres, "uk_stadium_applications_pending_user")).isTrue();
		assertThat(indexExists(postgres, "idx_stadium_application_evidence_application")).isTrue();
		assertThat(tableExists(postgres, "owner_requests")).isFalse();
		assertThat(tableExists(postgres, "owner_request_evidences")).isFalse();
	}

	private String queryScalar(PostgreSQLContainer postgres, String sql) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
				var statement = connection.createStatement();
				var result = statement.executeQuery(sql)) {
			assertThat(result.next()).isTrue();
			return result.getString(1);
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
