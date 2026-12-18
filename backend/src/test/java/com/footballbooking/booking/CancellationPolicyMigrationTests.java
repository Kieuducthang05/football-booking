package com.footballbooking.booking;

import static org.assertj.core.api.Assertions.*;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class CancellationPolicyMigrationTests {
	@Test void latestPrePolicyUpgradePreservesPaymentEvidenceCompletionHistoryAndUnknownSnapshots() throws Exception {
		try (var postgres = new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("football_booking_demo_bd01")) {
			postgres.start();
			var config = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).locations("classpath:db/migration");
			// Resolve the baseline from this checkout, not from uncommitted migrations elsewhere.
			var availableVersions = java.util.Arrays.stream(config.load().info().all())
					.map(org.flywaydb.core.api.MigrationInfo::getVersion)
					.filter(java.util.Objects::nonNull).toList();
			var policyVersion = org.flywaydb.core.api.MigrationVersion.fromVersion("40");
			var baseline = availableVersions.stream().filter(version -> version.compareTo(policyVersion) < 0)
					.max(java.util.Comparator.naturalOrder()).orElseThrow();
			assertThat(baseline).isGreaterThanOrEqualTo(org.flywaydb.core.api.MigrationVersion.fromVersion("38"));
			boolean hasV39 = availableVersions.contains(org.flywaydb.core.api.MigrationVersion.fromVersion("39"));
			config.target(baseline).load().migrate();
			try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()); var sql = connection.createStatement()) {
				connection.setAutoCommit(false);
				sql.executeUpdate("""
						INSERT INTO users (id,email,password_hash,full_name,role,status)
						VALUES (1,'migration-owner@example.com','hash','Owner','OWNER','ACTIVE'), (2,'migration-customer@example.com','hash','Customer','CUSTOMER','ACTIVE');
						INSERT INTO stadiums (id,owner_id,name,address,city,phone,status) VALUES (1,1,'Upgrade','Address','City','+84900000000','ACTIVE');
						INSERT INTO fields (id,stadium_id,name,field_type,status) VALUES (1,1,'Field','FIVE_A_SIDE','ACTIVE');
						INSERT INTO bookings (id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
						VALUES (1,'BK-V38',2,1,DATE '2036-01-01',TIME '08:00',TIME '09:00',150000,150000,'CONFIRMED','Customer','+84900000000');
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
				boolean hasCompletionLedger = "true".equals(scalar(sql, "SELECT (to_regclass('booking_completion_attempts') IS NOT NULL)::text"));
				assertThat(hasCompletionLedger).isEqualTo(hasV39);
				System.out.printf("BD02_POLICY_UPGRADE baseline=%s completionLedger=%s%n", baseline, hasCompletionLedger);
                if (hasCompletionLedger) sql.executeUpdate("INSERT INTO booking_completion_attempts VALUES (1, now(), 'SKIPPED', 'UNKNOWN_LEGACY', 1)");
                String before = snapshot(sql);
				Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).locations("classpath:db/migration").load().migrate();
				assertThat(snapshot(sql)).isEqualTo(before);
				if (hasCompletionLedger) assertThat(scalar(sql, "SELECT count(*) FROM booking_completion_attempts")).isEqualTo("1");
				assertThat(scalar(sql, "SELECT temporal_snapshot_provenance || ':' || (end_at IS NULL)::text FROM bookings WHERE id = 1")).isEqualTo("LEGACY_UNKNOWN:true");
				if (hasCompletionLedger) assertThat(scalar(sql, "SELECT indexdef FROM pg_indexes WHERE indexname = 'idx_bookings_completion_due'")).contains("end_at, id").contains("CONFIRMED");
				assertThatThrownBy(() -> sql.executeUpdate("UPDATE online_payment_completions SET provider_transaction_id = 'tamper'"))
						.hasMessageContaining("immutable");
				if (hasCompletionLedger) assertThatThrownBy(() -> sql.executeUpdate("INSERT INTO booking_completion_attempts VALUES (1,now(),'INVALID','test',1)"))
						.hasMessageContaining("check constraint");
			}
		}
	}

    @Test void freshMigrationSeedIsExplicitIdempotentAndRequiresDemoMarker() throws Exception {
        try (var postgres = new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("football_booking_demo_bd01")) {
            postgres.start();
            Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration").load().migrate();
            try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()); var sql = connection.createStatement()) {
                assertThat(scalar(sql, "SELECT count(*) FROM stadium_cancellation_policies")).isEqualTo("0");
                sql.executeUpdate("""
                    INSERT INTO users(id,email,password_hash,full_name,role,status) VALUES (1,'seed@example.com','hash','Owner','OWNER','ACTIVE');
                    INSERT INTO stadiums(id,owner_id,name,address,city,phone,status) VALUES (1,1,'Seed','Address','City','+84900000000','ACTIVE');
                    """);
                sql.execute("SELECT set_config('app.seed.stadium_id','1',false), set_config('app.seed.owner_id','1',false)");
                String seed = java.nio.file.Files.readString(java.nio.file.Path.of("../scripts/demo/seed-cancellation-policy.sql"));
                assertThatThrownBy(() -> sql.execute(seed)).hasMessageContaining("DEMO marker");
                sql.execute("CREATE TABLE booking_demo_environment(environment text PRIMARY KEY)");
                assertThatThrownBy(() -> sql.execute(seed)).hasMessageContaining("marker missing");
                sql.execute("INSERT INTO booking_demo_environment VALUES ('DEMO')");
                sql.execute(seed); sql.execute(seed);
                assertThat(scalar(sql, "SELECT count(*) FROM stadium_cancellation_policies")).isEqualTo("1");
                assertThat(scalar(sql, "SELECT tiers::text FROM stadium_cancellation_policies")).contains("1440").contains("100");
                sql.execute("SELECT set_config('app.seed.owner_id','2',false)");
                assertThatThrownBy(() -> sql.execute(seed)).hasMessageContaining("does not match");
                assertThatThrownBy(() -> sql.executeUpdate("""
                    INSERT INTO stadium_cancellation_policies(stadium_id,version,created_by,created_at,tiers)
                    VALUES (1,2,1,now(),'[{"cutoffMinutes":0,"refundPercentage":90},{"cutoffMinutes":60,"refundPercentage":25}]')
                    """)).hasMessageContaining("Invalid cancellation policy");
                assertThat(scalar(sql, "SELECT count(*) FROM stadium_cancellation_policies")).isEqualTo("1");
            }
        }
    }

	private String snapshot(java.sql.Statement sql) throws Exception {
		StringBuilder result = new StringBuilder();
		for (String table : java.util.List.of("bookings", "payments", "payment_attempts", "payment_provider_events", "online_payment_completions", "payment_provider_event_raw_evidence", "booking_completion_attempts", "booking_status_history"))
			if ("true".equals(scalar(sql, "SELECT (to_regclass('" + table + "') IS NOT NULL)::text")))
                result.append(scalar(sql, "SELECT jsonb_agg(to_jsonb(t))::text FROM " + table + " t"));
		return result.toString();
	}
	private String scalar(java.sql.Statement sql, String query) throws Exception { try (var rs = sql.executeQuery(query)) { rs.next(); return rs.getString(1); } }
}
