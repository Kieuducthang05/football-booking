package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class FreshDatabaseMigrationTests {

	private static final int CURRENT_MIGRATION_COUNT = 41;

	@Test
	void migrationsCreateTheCurrentSchemaFromScratch() throws Exception {
		try (PostgreSQLContainer postgres = postgres("fresh_fixed_slot_schema")) {
			postgres.start();
			migrate(postgres, null);

			assertCurrentSchema(postgres);
		}
	}

	@Test
	void migrationsUpgradeVnPaySchemaAndInvalidateExistingResetCodes() throws Exception {
		try (PostgreSQLContainer postgres = postgres("v38_vnpay_security_upgrade")) {
			postgres.start();
			migrate(postgres, "38");
			assertSuccessfulMigrationCount(postgres, 38);

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO users (id, email, password_hash, full_name, role, status)
						VALUES (4001, 'v38-customer@example.test', 'fixture-hash', 'Existing customer', 'CUSTOMER', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO password_reset_codes (id, user_id, code_hash, expires_at, max_attempts)
						VALUES (4101, 4001, 'fixture-hash', CURRENT_TIMESTAMP + INTERVAL '10 minutes', 5)
						""");
				statement.executeUpdate("""
						INSERT INTO stored_files (id, uploaded_by, purpose, status, original_file_name,
						                         content_type, file_size, storage_key, checksum_sha256, deleted_at)
						VALUES (3901, 4001, 'CHAT_ATTACHMENT', 'DELETED', 'old.pdf',
						        'application/pdf', 1, '00000000-0000-4000-8000-000000003901.pdf',
						        repeat('b', 64), CURRENT_TIMESTAMP)
						""");
			}
			String vnpayHistory = queryScalar(postgres, """
					SELECT string_agg(script || ':' || checksum, ',' ORDER BY installed_rank)
					FROM flyway_schema_history WHERE version IN ('37', '38')
					""");

			migrate(postgres, null);
			assertCurrentSchema(postgres);
			assertThat(queryScalar(postgres, """
					SELECT string_agg(script || ':' || checksum, ',' ORDER BY installed_rank)
					FROM flyway_schema_history WHERE version IN ('37', '38')
					""")).isEqualTo(vnpayHistory);
			assertThat(queryScalar(postgres, "SELECT auth_version FROM users WHERE id = 4001"))
					.isEqualTo("0");
			assertThat(queryScalar(postgres, "SELECT (used_at IS NOT NULL)::text FROM password_reset_codes WHERE id = 4101"))
					.isEqualTo("true");
			assertThat(queryScalar(postgres, "SELECT (physical_deleted_at IS NULL)::text FROM stored_files WHERE id = 3901"))
					.isEqualTo("true");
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
	void v32BackfillsCurrentSourceGenerationWithoutRewritingExistingIdentity()
			throws Exception {
		try (PostgreSQLContainer postgres = postgres("v31_source_generation_upgrade")) {
			postgres.start();
			migrate(postgres, "31");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
				connection.setAutoCommit(false);
				try (var statement = connection.createStatement()) {
					statement.executeUpdate("""
							INSERT INTO users (id, email, password_hash, full_name, role, status)
							VALUES (7501, 'generation-owner@example.com', 'hash',
							        'Generation Owner', 'OWNER', 'ACTIVE')
							""");
					statement.executeUpdate("""
							INSERT INTO stadiums (id, owner_id, name, address, city, phone, status)
							VALUES (7510, 7501, 'Generation Stadium', '1 History Street',
							        'Ho Chi Minh City', '+84901234567', 'ACTIVE')
							""");
					statement.executeUpdate("""
							INSERT INTO fields (id, stadium_id, name, field_type, status)
							VALUES (7520, 7510, 'Generation Field', 'FIVE_A_SIDE', 'ACTIVE')
							""");
					statement.executeUpdate("""
							INSERT INTO field_occupancy_days (field_id, booking_date, created_at)
							VALUES (7520, DATE '2036-01-02', TIMESTAMPTZ '2035-12-01 00:00:00Z')
							""");
					statement.executeUpdate("""
							INSERT INTO field_slot_overrides (
							    id, field_id, specific_date, override_scope, slot_template_id,
							    availability_status, reason, occupancy_id,
							    occupancy_source_id, occupancy_source_type)
							VALUES (
							    7530, 7520, DATE '2036-01-02', 'FULL_DAY', NULL,
							    'CLOSED', 'V31 upgrade fixture',
							    '10000000-0000-0000-0000-000000000001',
							    '20000000-0000-0000-0000-000000000001', 'CLOSURE')
							""");
					statement.executeUpdate("""
							INSERT INTO field_slot_occupancies (
							    id, field_id, booking_date, slot_plan_id, slot_template_id,
							    start_at, end_at, source_type, source_id, created_at,
							    created_actor_type, created_by, correlation_id)
							VALUES (
							    '10000000-0000-0000-0000-000000000001',
							    7520, DATE '2036-01-02', NULL, NULL,
							    TIMESTAMPTZ '2036-01-01 17:00:00Z',
							    TIMESTAMPTZ '2036-01-02 17:00:00Z',
							    'CLOSURE', '20000000-0000-0000-0000-000000000001',
							    TIMESTAMPTZ '2035-12-01 00:00:00Z',
							    'SYSTEM', NULL, '30000000-0000-0000-0000-000000000001')
							""");
				}
				connection.commit();
			}

			String occupancyBefore = queryScalar(postgres, """
					SELECT row_to_json(occupancy)::text
					FROM field_slot_occupancies occupancy
					WHERE id = '10000000-0000-0000-0000-000000000001'
					""");
			String overrideBefore = queryScalar(postgres, """
					SELECT occupancy_id::text || ':' || occupancy_source_id::text
					       || ':' || occupancy_source_type
					FROM field_slot_overrides WHERE id = 7530
					""");

			migrate(postgres, null);

			assertSuccessfulMigrationCount(postgres, CURRENT_MIGRATION_COUNT);
			assertThat(queryScalar(postgres, """
					SELECT generation_number || ':' || field_slot_override_id || ':'
					       || source_id::text || ':' || source_type
					FROM occupancy_source_generations
					WHERE occupancy_id = '10000000-0000-0000-0000-000000000001'
					""")).isEqualTo(
					"1:7530:20000000-0000-0000-0000-000000000001:CLOSURE");
			assertThat(queryScalar(postgres, """
					SELECT row_to_json(occupancy)::text
					FROM field_slot_occupancies occupancy
					WHERE id = '10000000-0000-0000-0000-000000000001'
					""")).isEqualTo(occupancyBefore);
			assertThat(queryScalar(postgres, """
					SELECT occupancy_id::text || ':' || occupancy_source_id::text
					       || ':' || occupancy_source_type
					FROM field_slot_overrides WHERE id = 7530
					""")).isEqualTo(overrideBefore);

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
				assertThatThrownBy(() -> {
					try (var statement = connection.createStatement()) {
						statement.executeUpdate("""
								UPDATE occupancy_source_generations
								SET generation_number = 2
								WHERE occupancy_id = '10000000-0000-0000-0000-000000000001'
								""");
					}
				})
						.hasMessageContaining("occupancy source generation history is immutable");
			}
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

			// This fixture deliberately contains unresolved legacy temporal evidence.
			// It validates V27/V28/V30 behavior and must not cross the strict V31 gate.
			migrate(postgres, "30");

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

	@Test
	void migrationBackfillsDeterministicLegacyOccupancyFromAV28Upgrade()
			throws Exception {
		try (PostgreSQLContainer postgres = postgres("v28_occupancy_foundation_upgrade")) {
			postgres.start();
			migrate(postgres, "28");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO users (id, email, password_hash, full_name, role, status)
						VALUES
						  (9401, 'occupancy-owner@example.com', 'hash', 'Occupancy Owner', 'OWNER', 'ACTIVE'),
						  (9402, 'occupancy-customer@example.com', 'hash', 'Occupancy Customer', 'CUSTOMER', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO stadiums (id, owner_id, name, address, city, phone, status)
						VALUES (9410, 9401, 'Occupancy Stadium', '1 Upgrade Street',
						        'Ho Chi Minh City', '+84901234567', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO fields (id, stadium_id, name, field_type, status)
						VALUES (9420, 9410, 'Occupancy Field', 'FIVE_A_SIDE', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO field_slot_plans (
						    id, field_id, name, duration_minutes, break_minutes,
						    window_start_time, window_end_time, effective_from, status)
						VALUES (9421, 9420, 'Historical exact plan', 60, 0,
						        TIME '18:00', TIME '19:00', DATE '2026-01-01', 'PUBLISHED')
						""");
				statement.executeUpdate("""
						INSERT INTO field_slot_templates (
						    id, slot_plan_id, start_time, end_time, price_amount, is_bookable, display_order)
						VALUES (9422, 9421, TIME '18:00', TIME '19:00', 100000, TRUE, 0)
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone, pricing_mode,
						    slot_template_id, slot_duration_minutes, fixed_slot_price,
						    start_at, end_at, temporal_snapshot_provenance)
						VALUES (9430, 'BK-OCCUPANCY-UPGRADE', 9402, 9420, DATE '2026-10-01',
						        TIME '18:00', TIME '19:00', 100000, 100000, 'CONFIRMED',
						        'Occupancy Customer', '+84901234567', 'FIXED_SLOT', 9422, 60, 100000,
						        TIMESTAMPTZ '2026-10-01 11:00:00Z', TIMESTAMPTZ '2026-10-01 12:00:00Z',
						        'NATIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date, start_time, end_time,
						    unit_price, total_price, status, contact_name, contact_phone, pricing_mode,
						    start_at, end_at, temporal_snapshot_provenance)
						VALUES
						  (9431, 'BK-OCC-RANGE', 9402, 9420, DATE '2026-10-02', TIME '17:30', TIME '19:30',
						   100000, 100000, 'CONFIRMED', 'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
						   TIMESTAMPTZ '2026-10-02 10:30:00Z', TIMESTAMPTZ '2026-10-02 12:30:00Z', 'NATIVE'),
						  (9432, 'BK-OCC-CONFLICT-A', 9402, 9420, DATE '2026-10-03', TIME '18:00', TIME '19:00',
						   100000, 100000, 'CONFIRMED', 'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
						   TIMESTAMPTZ '2026-10-03 11:00:00Z', TIMESTAMPTZ '2026-10-03 12:00:00Z', 'NATIVE'),
						  (9433, 'BK-OCC-CONFLICT-B', 9402, 9420, DATE '2026-10-03', TIME '18:30', TIME '19:30',
						   100000, 100000, 'CONFIRMED', 'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
						   TIMESTAMPTZ '2026-10-03 11:30:00Z', TIMESTAMPTZ '2026-10-03 12:30:00Z', 'NATIVE'),
						  (9434, 'BK-OCC-UNKNOWN', 9402, 9420, DATE '2026-10-04', TIME '18:00', TIME '19:00',
						   100000, 100000, 'CONFIRMED', 'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
						   NULL, NULL, 'LEGACY_UNKNOWN'),
						  (9435, 'BK-OCC-INACTIVE', 9402, 9420, DATE '2026-10-05', TIME '18:00', TIME '19:00',
						   100000, 100000, 'COMPLETED', 'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
						   TIMESTAMPTZ '2026-10-05 11:00:00Z', TIMESTAMPTZ '2026-10-05 12:00:00Z', 'NATIVE'),
						  (9436, 'BK-OCC-CLOSURE-CONFLICT', 9402, 9420, DATE '2026-10-06', TIME '18:00', TIME '19:00',
						   100000, 100000, 'CONFIRMED', 'Occupancy Customer', '+84901234567', 'HOURLY_LEGACY',
						   TIMESTAMPTZ '2026-10-06 11:00:00Z', TIMESTAMPTZ '2026-10-06 12:00:00Z', 'NATIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO field_slot_overrides (
						    id, field_id, specific_date, override_scope, slot_template_id, availability_status)
						VALUES
						  (9440, 9420, DATE '2026-10-06', 'FULL_DAY', NULL, 'CLOSED'),
						  (9441, 9420, DATE '2026-10-07', 'FULL_DAY', NULL, 'CLOSED')
						""");
			}

			migrate(postgres, "30");

			assertSuccessfulMigrationCount(postgres, 30);
			assertThat(queryScalar(postgres,
					"SELECT COUNT(*)::text FROM bookings WHERE id = 9430"))
					.isEqualTo("1");
			assertThat(queryScalar(postgres,
					"SELECT occupancy_source_type FROM bookings WHERE id = 9430"))
					.isEqualTo("LEGACY_BOOKING");
			assertThat(queryScalar(postgres, """
					SELECT occupancy.slot_template_id::text FROM field_slot_occupancies occupancy
					JOIN bookings booking ON booking.occupancy_id = occupancy.id
					WHERE booking.id = 9430
					""")).isEqualTo("9422");
			assertThat(queryScalar(postgres, """
					SELECT occupancy_source_type || ':' || (occupancy.slot_template_id IS NULL)::text
					FROM bookings booking JOIN field_slot_occupancies occupancy ON occupancy.id = booking.occupancy_id
					WHERE booking.id = 9431
					""")).isEqualTo("LEGACY_BOOKING:true");
			assertThat(queryScalar(postgres, """
					SELECT count(*)::text FROM legacy_occupancy_case_bookings mapping
					JOIN legacy_occupancy_cases legacy_case ON legacy_case.id = mapping.case_id
					WHERE legacy_case.case_kind = 'CONFLICT_GROUP' AND mapping.booking_id IN (9432, 9433)
					""")).isEqualTo("2");
			assertThat(queryScalar(postgres,
					"SELECT occupancy_id::text FROM bookings WHERE id IN (9432, 9433) ORDER BY id LIMIT 1"))
					.isNull();
			assertThat(queryScalar(postgres, """
					SELECT occupancy.source_type || ':' ||
					       to_char(occupancy.start_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI') || ':' ||
					       to_char(occupancy.end_at AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI')
					FROM legacy_occupancy_case_bookings mapping
					JOIN legacy_occupancy_cases legacy_case ON legacy_case.id = mapping.case_id
					JOIN field_slot_occupancies occupancy ON occupancy.id = legacy_case.occupancy_id
					WHERE mapping.booking_id = 9434
					""")).isEqualTo("LEGACY_QUARANTINE:2026-10-03 17:00:2026-10-04 17:00");
			assertThat(queryScalar(postgres,
					"SELECT count(*)::text FROM field_slot_occupancies WHERE source_type = 'LEGACY_BOOKING'"
				)).isEqualTo("2");
			assertThat(queryScalar(postgres,
					"SELECT occupancy_id::text FROM bookings WHERE id = 9435"))
					.isNull();
			assertThat(queryScalar(postgres, """
					SELECT count(*)::text
					FROM legacy_occupancy_case_bookings booking_mapping
					JOIN legacy_occupancy_case_overrides override_mapping
					  ON override_mapping.case_id = booking_mapping.case_id
					WHERE booking_mapping.booking_id = 9436 AND override_mapping.override_id = 9440
					""")).isEqualTo("1");
			assertThat(queryScalar(postgres, """
					SELECT occupancy.source_type FROM field_slot_overrides override_row
					JOIN field_slot_occupancies occupancy ON occupancy.id = override_row.occupancy_id
					WHERE override_row.id = 9441
					""")).isEqualTo("CLOSURE");
			assertThat(queryScalar(postgres, """
					SELECT total_candidate_rows || ':' || exact_fixed_slot_rows || ':' || protective_range_rows
					FROM legacy_occupancy_preflight_reports WHERE run_key = 'S1-02-V1'
					""")).isEqualTo("9:1:4");
			assertThat(queryScalar(postgres, """
					SELECT active_non_quarantined_rows || ':' || active_non_quarantined_represented_rows
					       || ':' || unresolved_quarantine_cases || ':' || s1_03_ready
					FROM legacy_occupancy_backfill_readiness WHERE run_key = 'S1-02-V1'
					""")).isEqualTo("3:3:3:false");
			assertThat(queryScalar(postgres,
					"SELECT COUNT(*)::text FROM field_slot_occupancies"))
					.isEqualTo("6");

			String exactOccupancyId = queryScalar(postgres,
					"SELECT occupancy_id::text FROM bookings WHERE id = 9430");
			String candidateChecksum = queryScalar(postgres, """
					SELECT candidate_checksum FROM legacy_occupancy_preflight_reports
					WHERE run_key = 'S1-02-V1'
					""");
			String occupancyHistoryChecksum = queryScalar(postgres, """
					SELECT md5(string_agg(row_to_json(occupancy)::text, '|' ORDER BY occupancy.id))
					FROM field_slot_occupancies occupancy
					""");
			String quarantineChecksum = queryScalar(postgres, """
					SELECT md5(
					  COALESCE((SELECT string_agg(row_to_json(legacy_case)::text, '|'
					                     ORDER BY legacy_case.id)
					            FROM legacy_occupancy_cases legacy_case), '') || '::' ||
					  COALESCE((SELECT string_agg(row_to_json(mapping)::text, '|'
					                     ORDER BY mapping.case_id, mapping.booking_id)
					            FROM legacy_occupancy_case_bookings mapping), '') || '::' ||
					  COALESCE((SELECT string_agg(row_to_json(mapping)::text, '|'
					                     ORDER BY mapping.case_id, mapping.override_id)
					            FROM legacy_occupancy_case_overrides mapping), ''))
					""");

			assertThatThrownBy(() -> migrate(postgres, null))
					.hasStackTraceContaining("S1-03 readiness precondition failed")
					.hasStackTraceContaining("recorded_open_cases=3");

			assertSuccessfulMigrationCount(postgres, 30);
			assertThat(indexExists(postgres, "ux_field_slot_occupancies_active_slot")).isFalse();
			assertThat(constraintExists(postgres, "ex_field_slot_occupancies_active_range")).isFalse();
			assertThat(queryScalar(postgres, """
					SELECT count(*)::text FROM pg_extension WHERE extname = 'btree_gist'
					""")).isEqualTo("0");
			assertThat(queryScalar(postgres,
					"SELECT occupancy_id::text FROM bookings WHERE id = 9430"))
					.isEqualTo(exactOccupancyId);
			assertThat(queryScalar(postgres,
					"SELECT COUNT(*)::text FROM field_slot_occupancies"))
					.isEqualTo("6");
			assertThat(queryScalar(postgres,
					"SELECT COUNT(*)::text FROM legacy_occupancy_cases"))
					.isEqualTo("3");
			assertThat(queryScalar(postgres, """
					SELECT count(*)::text FROM legacy_occupancy_cases WHERE status = 'OPEN'
					""")).isEqualTo("3");
			assertThat(queryScalar(postgres, """
					SELECT candidate_checksum FROM legacy_occupancy_preflight_reports
					WHERE run_key = 'S1-02-V1'
					""")).isEqualTo(candidateChecksum);
			assertThat(queryScalar(postgres, """
					SELECT md5(string_agg(row_to_json(occupancy)::text, '|' ORDER BY occupancy.id))
					FROM field_slot_occupancies occupancy
					""")).isEqualTo(occupancyHistoryChecksum);
			assertThat(queryScalar(postgres, """
					SELECT md5(
					  COALESCE((SELECT string_agg(row_to_json(legacy_case)::text, '|'
					                     ORDER BY legacy_case.id)
					            FROM legacy_occupancy_cases legacy_case), '') || '::' ||
					  COALESCE((SELECT string_agg(row_to_json(mapping)::text, '|'
					                     ORDER BY mapping.case_id, mapping.booking_id)
					            FROM legacy_occupancy_case_bookings mapping), '') || '::' ||
					  COALESCE((SELECT string_agg(row_to_json(mapping)::text, '|'
					                     ORDER BY mapping.case_id, mapping.override_id)
					            FROM legacy_occupancy_case_overrides mapping), ''))
					""")).isEqualTo(quarantineChecksum);
			assertThat(queryScalar(postgres, """
					SELECT active_non_quarantined_rows || ':' || active_non_quarantined_represented_rows
					       || ':' || unresolved_quarantine_cases || ':' || s1_03_ready
					FROM legacy_occupancy_backfill_readiness WHERE run_key = 'S1-02-V1'
					""")).isEqualTo("3:3:3:false");
		}
	}

	@Test
	void v36PreservesLegacyHistoryWithoutFabricatingActorMetadata() throws Exception {
		try (PostgreSQLContainer postgres = postgres("v35_booking_history_upgrade")) {
			postgres.start();
			migrate(postgres, "9");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO users (id, email, password_hash, full_name, role, status)
						VALUES
						  (9701, 'history-owner@example.com', 'hash', 'History Owner', 'OWNER', 'ACTIVE'),
						  (9702, 'history-customer@example.com', 'hash', 'History Customer', 'CUSTOMER', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO stadiums (
						    id, owner_id, name, address, district, city, latitude, longitude,
						    phone, status)
						VALUES (
						    9710, 9701, 'History Stadium', '1 Audit Street', 'District 1',
						    'Ho Chi Minh City', 10.77, 106.70, '+84901234567', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO fields (id, stadium_id, name, field_type, status)
						VALUES (9720, 9710, 'History Field', 'FIVE_A_SIDE', 'ACTIVE')
						""");
				statement.executeUpdate("""
						INSERT INTO bookings (
						    id, booking_code, customer_id, field_id, booking_date,
						    start_time, end_time, unit_price, total_price, status,
						    contact_name, contact_phone)
						VALUES (
						    9730, 'BK-HISTORY-UPGRADE', 9702, 9720, DATE '2026-07-02',
						    TIME '10:00', TIME '11:00', 150000, 150000, 'COMPLETED',
						    'History Customer', '+84907654321')
						""");
				statement.executeUpdate("""
						INSERT INTO booking_status_history (
						    id, booking_id, old_status, new_status, changed_by, reason, created_at)
						VALUES (
						    9740, 9730, 'CONFIRMED', 'COMPLETED', 9701,
						    'Historical completion', TIMESTAMPTZ '2026-07-02 04:00:00Z')
						""");
			}

			migrate(postgres, null);

			assertSuccessfulMigrationCount(postgres, CURRENT_MIGRATION_COUNT);
			assertThat(queryScalar(postgres, """
					SELECT old_status || ':' || new_status || ':' || changed_by || ':' || reason
					FROM booking_status_history WHERE id = 9740
					""")).isEqualTo(
						"CONFIRMED:COMPLETED:9701:Historical completion");
			assertThat(queryScalar(postgres, """
					SELECT actor_type FROM booking_status_history WHERE id = 9740
					""")).isNull();
			assertThat(queryScalar(postgres, """
					SELECT transition_source FROM booking_status_history WHERE id = 9740
					""")).isNull();
			assertThat(queryScalar(postgres, """
					SELECT correlation_id FROM booking_status_history WHERE id = 9740
					""")).isNull();

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var statement = connection.createStatement()) {
				statement.executeUpdate("""
						INSERT INTO booking_status_history (
						    booking_id, old_status, new_status, changed_by, actor_type,
						    transition_source, correlation_id, reason, created_at)
						VALUES (
						    9730, NULL, 'COMPLETED', NULL, 'SYSTEM', 'SYSTEM_COMPLETION',
						    'scheduler-9730', 'System audit fixture',
						    TIMESTAMPTZ '2026-07-02 04:00:01Z')
						""");
			}
			assertThat(queryScalar(postgres, """
					SELECT actor_type || ':' || transition_source || ':' || correlation_id
					FROM booking_status_history WHERE correlation_id = 'scheduler-9730'
					""")).isEqualTo("SYSTEM:SYSTEM_COMPLETION:scheduler-9730");

			try (var connection = DriverManager.getConnection(
					postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
				assertThatThrownBy(() -> {
					try (var statement = connection.createStatement()) {
						statement.executeUpdate("""
								INSERT INTO booking_status_history (
								    booking_id, old_status, new_status, changed_by, reason)
								VALUES (9730, 'CONFIRMED', 'COMPLETED', 9701, 'Missing V36 metadata')
								""");
					}
				})
						.hasMessageContaining("ck_booking_status_history_actor_identity");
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
		assertSuccessfulMigrationCount(postgres, CURRENT_MIGRATION_COUNT);
		assertThat(List.of(
				"field_slot_plans",
				"field_slot_plan_days",
				"field_slot_templates",
				"field_slot_overrides",
				"field_occupancy_days",
				"field_slot_occupancies",
				"occupancy_source_generations",
				"legacy_occupancy_cases",
				"legacy_occupancy_case_bookings",
				"legacy_occupancy_backfill_readiness",
				"refunds",
				"payment_attempts",
				"payment_provider_events",
				"payment_provider_event_raw_evidence",
				"online_payment_completions"))
				.allMatch(table -> {
					try {
						return tableExists(postgres, table);
					}
					catch (Exception exception) {
						throw new IllegalStateException(exception);
					}
				});
		assertThat(columnExists(postgres, "stored_files", "physical_deleted_at")).isTrue();
		assertThat(columnExists(postgres, "users", "auth_version")).isTrue();
		assertThat(columnExists(postgres, "refresh_tokens", "auth_version")).isTrue();
		assertThat(columnExists(postgres, "password_reset_codes", "auth_version")).isTrue();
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
		assertThat(columnExists(postgres, "bookings", "occupancy_id")).isTrue();
		assertThat(columnExists(postgres, "bookings", "occupancy_source_id")).isTrue();
		assertThat(columnExists(postgres, "bookings", "occupancy_source_type")).isTrue();
		assertThat(columnExists(postgres, "bookings", "create_command_key")).isTrue();
		assertThat(columnExists(postgres, "bookings", "create_command_fingerprint")).isTrue();
		assertThat(constraintExists(postgres, "ck_payments_status")).isTrue();
		assertThat(constraintExists(postgres, "ck_payments_amount_whole_vnd")).isTrue();
		assertThat(constraintExists(postgres, "ck_refunds_status")).isTrue();
		assertThat(constraintExists(postgres, "ck_refunds_refunded_evidence")).isTrue();
		assertThat(columnExists(postgres, "booking_status_history", "actor_type")).isTrue();
		assertThat(columnExists(postgres, "booking_status_history", "transition_source")).isTrue();
		assertThat(columnExists(postgres, "booking_status_history", "correlation_id")).isTrue();
		assertThat(constraintExists(postgres,
				"ck_booking_status_history_actor_identity")).isTrue();
		assertThat(constraintExists(postgres,
				"ck_booking_status_history_new_audit_complete")).isTrue();
		assertThat(indexExists(postgres, "ix_booking_status_history_correlation")).isTrue();
		assertThat(indexExists(postgres, "uk_refunds_attempt_reference")).isTrue();
		assertThat(indexExists(postgres, "uk_payment_attempts_provider_txn_ref")).isTrue();
		assertThat(indexExists(postgres, "uk_payment_provider_events_fingerprint")).isTrue();
		assertThat(indexExists(postgres, "idx_payment_provider_event_raw_purge")).isTrue();
		assertThat(constraintExists(postgres, "ck_payment_provider_events_pending_effect")).isTrue();
		assertThat(constraintExists(postgres, "ck_bookings_create_command_identity_pair")).isTrue();
		assertThat(constraintExists(postgres,
				"ck_bookings_create_command_fingerprint_sha256")).isTrue();
		assertThat(indexExists(postgres, "ux_bookings_customer_create_command_key")).isTrue();
		assertThat(columnExists(postgres, "field_slot_overrides", "occupancy_id")).isTrue();
		assertThat(columnExists(postgres, "field_slot_overrides", "deleted_at")).isTrue();
		assertThat(queryScalar(postgres, """
				SELECT indexdef FROM pg_indexes
				WHERE schemaname = 'public' AND indexname = 'ux_field_slot_overrides_slot'
				""")).contains("deleted_at IS NULL");
		assertThat(queryScalar(postgres, """
				SELECT indexdef FROM pg_indexes
				WHERE schemaname = 'public' AND indexname = 'ux_field_slot_overrides_full_day'
				""")).contains("deleted_at IS NULL");
		assertThat(columnExists(postgres, "field_slot_occupancies", "occupied_during")).isTrue();
		assertThat(queryScalar(postgres, """
				SELECT data_type FROM information_schema.columns
				WHERE table_schema = 'public'
				  AND table_name = 'field_slot_occupancies'
				  AND column_name = 'occupied_during'
				""")).isEqualTo("tstzrange");
		assertThat(constraintExists(postgres, "fk_field_slot_occupancies_plan_field")).isTrue();
		assertThat(constraintExists(postgres, "fk_field_slot_occupancies_template_plan")).isTrue();
		assertThat(constraintExists(postgres, "fk_bookings_occupancy_source")).isTrue();
		assertThat(constraintExists(postgres, "fk_field_slot_overrides_occupancy_source")).isTrue();
		assertThat(constraintExists(postgres, "uk_bookings_occupancy_source_identity")).isTrue();
		assertThat(constraintExists(postgres,
				"uk_field_slot_overrides_occupancy_source_identity")).isTrue();
		assertThat(constraintExists(postgres, "ck_field_slot_occupancies_range")).isTrue();
		assertThat(constraintExists(postgres, "ux_field_slot_occupancies_source_lifecycle")).isTrue();
		assertThat(indexExists(postgres, "ux_field_slot_occupancies_active_slot")).isTrue();
		assertThat(constraintExists(postgres, "ex_field_slot_occupancies_active_range")).isTrue();
		assertThat(queryScalar(postgres, """
				SELECT active_non_quarantined_rows || ':' || active_non_quarantined_represented_rows
				       || ':' || unresolved_quarantine_cases || ':' || s1_03_ready
				FROM legacy_occupancy_backfill_readiness WHERE run_key = 'S1-02-V1'
				""")).isEqualTo("0:0:0:true");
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

	private boolean constraintExists(
			PostgreSQLContainer postgres,
			String constraintName) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
				var statement = connection.prepareStatement("""
						select exists (
						  select 1
						  from pg_constraint
						  where conname = ?
						)
						""")) {
			statement.setString(1, constraintName);
			try (var result = statement.executeQuery()) {
				return result.next() && result.getBoolean(1);
			}
		}
	}
}
