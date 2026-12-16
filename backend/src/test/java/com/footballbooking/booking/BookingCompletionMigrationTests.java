package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.*;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

class BookingCompletionMigrationTests {
	@Test void freshInstallHasOrderedHistoryAndCanRestart() throws Exception {
		try (var postgres = new PostgreSQLContainer("postgres:17-alpine")) {
			postgres.start();
			var candidate = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
					.locations("classpath:db/migration").load();
			candidate.migrate();
			candidate.validate();
			try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var sql = connection.createStatement()) {
				assertOrderedHistory(sql);
				assertThat(scalar(sql, "SELECT count(*) FROM booking_completion_attempts")).isEqualTo("0");
				assertThat(candidate.migrate().migrationsExecuted).isZero();
			}
		}
	}

	@ParameterizedTest
	@ValueSource(strings = {"38", "39", "40"})
	void migrationPreservesAppliedPaymentLedgerAndUnknownLegacyTimes(String version) throws Exception {
		try (var postgres = new PostgreSQLContainer("postgres:17-alpine")) {
			postgres.start();
			var config = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).locations("classpath:db/migration");
			if (version.equals("39")) config.locations("classpath:db/migration", "classpath:legacy-s207");
			config.target(version).load().migrate();
			try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()); var sql = connection.createStatement()) {
				connection.setAutoCommit(false);
				sql.executeUpdate("""
						INSERT INTO users (id,email,password_hash,full_name,role,status)
						VALUES (1,'migration-owner@example.com','hash','Owner','OWNER','ACTIVE'), (2,'migration-customer@example.com','hash','Customer','CUSTOMER','ACTIVE');
						INSERT INTO stadiums (id,owner_id,name,address,city,phone,status) VALUES (1,1,'Upgrade','Address','City','+84900000000','ACTIVE');
						INSERT INTO fields (id,stadium_id,name,field_type,status) VALUES (1,1,'Field','FIVE_A_SIDE','ACTIVE');
						INSERT INTO bookings (id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
						VALUES (1,'BK-V38',2,1,DATE '2036-01-01',TIME '08:00',TIME '09:00',150000,150000,'CONFIRMED','Customer','+84900000000');
						INSERT INTO booking_status_history (booking_id,old_status,new_status,actor_type,transition_source,correlation_id,reason)
						VALUES (1,'PENDING_PAYMENT','CONFIRMED','SYSTEM','VERIFIED_PAYMENT_CALLBACK','fixture-1','Verified payment');
						INSERT INTO payments (id,booking_id,amount,method,status,provider,payment_reference,provider_transaction_id,paid_at)
						VALUES (1,1,150000,'VNPAY','PAID','VNPAY','PAY-V38','900001',now());
						INSERT INTO payment_attempts (id,attempt_id,payment_id,provider,merchant_transaction_reference,merchant_account_fingerprint,expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at)
						VALUES (1,'00000000-0000-0000-0000-000000000001',1,'VNPAY','FBV38',repeat('a',64),150000,'VND','127.0.0.1',now(),now()+interval '15 minutes',now());
						INSERT INTO payment_provider_events (event_id,provider,event_fingerprint,attempt_id,payment_id,merchant_account_fingerprint,merchant_transaction_reference,provider_transaction_id,amount,currency,signature_verified,verification_status,normalized_result,effect_status,canonical_payload_hash,first_received_at,last_received_at,applied_event_id,effect_completed_at)
						VALUES ('00000000-0000-0000-0000-000000000010','VNPAY',repeat('b',64),1,1,repeat('a',64),'FBV38','900001',150000,'VND',true,'VERIFIED','SUCCESS','APPLIED',repeat('b',64),now(),now(),'00000000-0000-0000-0000-000000000010',now());
						INSERT INTO online_payment_completions (payment_id,booking_id,applied_event_id,provider,merchant_account_fingerprint,provider_transaction_id,completed_at)
						VALUES (1,1,'00000000-0000-0000-0000-000000000010','VNPAY',repeat('a',64),'900001',now());
						INSERT INTO payment_provider_event_raw_evidence (event_id,redacted_payload,payload_sha256,retained_at,purge_after)
						VALUES ('00000000-0000-0000-0000-000000000010','[REDACTED]',repeat('d',64),now(),now()+interval '180 days');
						""");
				connection.commit(); connection.setAutoCommit(true);
				assertThat(scalar(sql, "SELECT version FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1")).isEqualTo(version);
				if (version.equals("39")) {
					sql.executeUpdate("INSERT INTO booking_completion_attempts VALUES(1,now(),'SKIPPED','UNKNOWN_LEGACY',1)");
					String ledger = snapshot(sql);
					String migrations = "SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank)::text FROM flyway_schema_history h";
					String attempts = "SELECT jsonb_agg(to_jsonb(a))::text FROM booking_completion_attempts a";
					String history = scalar(sql, migrations);
					String worker = scalar(sql, attempts);
					var shipped = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
							.locations("classpath:db/migration").load();
					assertThatThrownBy(shipped::migrate).hasMessageContaining("applied migration not resolved locally: 39");
					assertThat(scalar(sql, migrations)).isEqualTo(history);
					assertThat(scalar(sql, attempts)).isEqualTo(worker);
					assertThat(snapshot(sql)).isEqualTo(ledger);
					assertThat(scalar(sql, "SELECT to_regclass('stadium_cancellation_policies') IS NULL")).isEqualTo("t");
					return;
				}
				assertThat(scalar(sql, "SELECT count(*) FROM flyway_schema_history WHERE version IN ('39','41','42')")).isEqualTo("0");
				assertThat(scalar(sql, "SELECT to_regclass('booking_completion_attempts') IS NULL AND to_regclass('idx_bookings_completion_due') IS NULL")).isEqualTo("t");
				boolean from40 = version.equals("40");
				if (from40) {
					sql.executeUpdate("""
							INSERT INTO stadium_cancellation_policies(stadium_id, version, created_by, created_at, tiers)
							VALUES (1,1,1,now(),'[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":60,"refundPercentage":50}]')
							""");
				}
				String policyQuery = "SELECT jsonb_agg(to_jsonb(p))::text FROM stadium_cancellation_policies p";
				String policy = from40 ? scalar(sql, policyQuery) : null;
				String priorHistory = "SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank)::text FROM flyway_schema_history h WHERE installed_rank <= "
						+ scalar(sql, "SELECT max(installed_rank) FROM flyway_schema_history");
				String history = scalar(sql, priorHistory);
				String before = snapshot(sql);
				var candidate = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
						.locations("classpath:db/migration").load();
				var result = candidate.migrate();
				assertThat(result.migrations.getFirst().version).isEqualTo(from40 ? "42" : "40");
				candidate.validate();
				assertOrderedHistory(sql);
				assertThat(candidate.migrate().migrationsExecuted).isZero();
				assertThat(scalar(sql, priorHistory)).isEqualTo(history);
				if (from40) assertThat(scalar(sql, policyQuery)).isEqualTo(policy);
				assertThat(snapshot(sql)).isEqualTo(before);
				assertThat(scalar(sql, "SELECT count(*) FROM booking_completion_attempts")).isEqualTo("0");
				assertThat(scalar(sql, "SELECT temporal_snapshot_provenance || ':' || (end_at IS NULL)::text FROM bookings WHERE id = 1")).isEqualTo("LEGACY_UNKNOWN:true");
				assertThat(scalar(sql, "SELECT indexdef FROM pg_indexes WHERE indexname = 'idx_bookings_completion_due'")).contains("end_at, id").contains("CONFIRMED");
				assertThatThrownBy(() -> sql.executeUpdate("UPDATE online_payment_completions SET provider_transaction_id = 'tamper'"))
						.hasMessageContaining("immutable");
				assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO booking_completion_attempts VALUES (1,now(),'INVALID','test',1)"))
						.hasMessageContaining("check constraint");
			}
		}
	}
	private void assertOrderedHistory(java.sql.Statement sql) throws Exception {
		assertThat(scalar(sql, """
				SELECT string_agg(version, ',' ORDER BY installed_rank) FROM flyway_schema_history
				WHERE version IN ('38','39','40','41','42') AND success
				""")).isEqualTo("38,40,42");
	}
	private String snapshot(java.sql.Statement sql) throws Exception {
		StringBuilder result = new StringBuilder();
		for (String table : java.util.List.of("bookings", "booking_status_history", "payments", "payment_attempts", "payment_provider_events", "online_payment_completions", "payment_provider_event_raw_evidence"))
			result.append(scalar(sql, "SELECT jsonb_agg(to_jsonb(t))::text FROM " + table + " t"));
		return result.toString();
	}
	private String scalar(java.sql.Statement sql, String query) throws Exception { try (var rs = sql.executeQuery(query)) { rs.next(); return rs.getString(1); } }
}
