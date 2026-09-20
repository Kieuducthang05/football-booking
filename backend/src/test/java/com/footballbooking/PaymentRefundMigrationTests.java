package com.footballbooking;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.DriverManager;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class PaymentRefundMigrationTests {

	@Test
	void v35PreservesLegacyEvidenceWithoutClaimingRefundSuccess() throws Exception {
		try (PostgreSQLContainer postgres = postgres("v34_payment_refund_upgrade")) {
			postgres.start();
			migrate(postgres, "34");
			insertLegacyFixture(postgres);

			migrate(postgres, null);

			assertThat(queryScalar(postgres,
					"SELECT status FROM payments WHERE id = 35101"))
					.isEqualTo("PAID");
			assertThat(queryScalar(postgres, """
					SELECT status || ':' || amount || ':' || attempt_reference || ':'
					       || COALESCE(provider_reference, 'NULL') || ':'
					       || COALESCE(evidence_reference, 'NULL') || ':' || review_reason
					FROM refunds WHERE payment_id = 35101
					"""))
					.isEqualTo(
							"NEEDS_REVIEW:150000.00:RF-LEGACY-35101:NULL:NULL:"
									+ "LEGACY_REFUNDED_WITHOUT_PROVIDER_ACKNOWLEDGEMENT");
			assertThat(queryScalar(postgres, """
					SELECT refund_reference || ':' || refund_reason || ':' || refunded_at
					FROM payments WHERE id = 35101
					"""))
					.startsWith("RF-LEGACY-35101:Legacy local refund marker:2026-08-02");

			assertThat(queryScalar(postgres,
					"SELECT status FROM payments WHERE id = 35102"))
					.isEqualTo("NEEDS_REVIEW");
			assertThat(queryScalar(postgres,
					"SELECT count(*)::text FROM refunds WHERE payment_id = 35102"))
					.isEqualTo("0");

			assertThat(queryScalar(postgres,
					"SELECT status || ':' || amount FROM payments WHERE id = 35103"))
					.isEqualTo("NEEDS_REVIEW:100000.50");
			assertThat(queryScalar(postgres,
					"SELECT count(*)::text FROM refunds WHERE payment_id = 35103"))
					.isEqualTo("0");
			assertThat(queryScalar(postgres, """
					SELECT string_agg(status, ',' ORDER BY id)
					FROM payments WHERE booking_id = 35031
					"""))
					.isEqualTo("PAID,PAID,NEEDS_REVIEW");
			assertThat(queryScalar(postgres, """
					SELECT count(*)::text FROM refunds
					WHERE payment_id IN (35101, 35104)
					"""))
					.isEqualTo("2");
			assertThat(queryScalar(postgres, """
					SELECT convalidated::text FROM pg_constraint
					WHERE conname = 'ck_payments_amount_whole_vnd'
					"""))
					.isEqualTo("false");
		}
	}

	private void insertLegacyFixture(PostgreSQLContainer postgres) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
				var statement = connection.createStatement()) {
			statement.executeUpdate("""
					INSERT INTO users (id, email, password_hash, full_name, role, status)
					VALUES
					  (35001, 's201-owner@example.com', 'hash', 'S2 Owner', 'OWNER', 'ACTIVE'),
					  (35002, 's201-customer@example.com', 'hash', 'S2 Customer', 'CUSTOMER', 'ACTIVE')
					""");
			statement.executeUpdate("""
					INSERT INTO stadiums (id, owner_id, name, address, city, phone, status)
					VALUES (35010, 35001, 'S2 Stadium', '1 Ledger Street',
					        'Ho Chi Minh City', '+84901234567', 'ACTIVE')
					""");
			statement.executeUpdate("""
					INSERT INTO fields (id, stadium_id, name, field_type, status)
					VALUES (35020, 35010, 'S2 Field', 'FIVE_A_SIDE', 'ACTIVE')
					""");
			statement.executeUpdate("""
					INSERT INTO bookings (
					    id, booking_code, customer_id, field_id, booking_date,
					    start_time, end_time, unit_price, total_price, status,
					    contact_name, contact_phone, pricing_mode)
					VALUES
					  (35031, 'BK-S201-REFUNDED', 35002, 35020, DATE '2026-08-02',
					   TIME '08:00', TIME '09:00', 150000, 150000, 'COMPLETED',
					   'S2 Customer', '+84901234567', 'HOURLY_LEGACY'),
					  (35032, 'BK-S201-CANCELLED', 35002, 35020, DATE '2026-08-03',
					   TIME '08:00', TIME '09:00', 120000, 120000, 'CANCELLED',
					   'S2 Customer', '+84901234567', 'HOURLY_LEGACY'),
					  (35033, 'BK-S201-FRACTIONAL', 35002, 35020, DATE '2026-08-04',
					   TIME '08:00', TIME '09:00', 100000.50, 100000.50, 'COMPLETED',
					   'S2 Customer', '+84901234567', 'HOURLY_LEGACY')
					""");
			statement.executeUpdate("""
					INSERT INTO payments (
					    id, booking_id, amount, method, status, provider,
					    payment_reference, provider_transaction_id, refund_reference,
					    paid_at, refunded_at, refund_reason)
					VALUES
					  (35101, 35031, 150000, 'VNPAY', 'REFUNDED', 'VNPAY',
					   'PAY-LEGACY-35101', 'VNPAY-PAID-35101', 'RF-LEGACY-35101',
					   TIMESTAMPTZ '2026-08-01 01:00:00Z',
					   TIMESTAMPTZ '2026-08-02 01:00:00Z', 'Legacy local refund marker'),
					  (35102, 35032, 120000, 'CASH', 'CANCELLED', NULL,
					   'PAY-LEGACY-35102', NULL, NULL, NULL, NULL, NULL),
					  (35103, 35033, 100000.50, 'VNPAY', 'REFUNDED', 'VNPAY',
					   'PAY-LEGACY-35103', 'VNPAY-PAID-35103', 'RF-LEGACY-35103',
					   TIMESTAMPTZ '2026-08-03 01:00:00Z',
					   TIMESTAMPTZ '2026-08-04 01:00:00Z', 'Ambiguous fractional amount'),
					  (35104, 35031, 150000, 'VNPAY', 'REFUNDED', 'VNPAY',
					   'PAY-LEGACY-35104', 'VNPAY-PAID-35104', 'RF-LEGACY-35104',
					   TIMESTAMPTZ '2026-08-05 01:00:00Z',
					   TIMESTAMPTZ '2026-08-06 01:00:00Z', 'Second historical refund'),
					  (35105, 35031, 150000, 'CASH', 'CANCELLED', NULL,
					   'PAY-LEGACY-35105', NULL, NULL, NULL, NULL, NULL)
					""");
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

	private String queryScalar(PostgreSQLContainer postgres, String sql) throws Exception {
		try (var connection = DriverManager.getConnection(
				postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
				var statement = connection.createStatement();
				var result = statement.executeQuery(sql)) {
			assertThat(result.next()).isTrue();
			return result.getString(1);
		}
	}
}
