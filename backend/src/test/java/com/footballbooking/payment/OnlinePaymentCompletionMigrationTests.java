package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class OnlinePaymentCompletionMigrationTests {

	@Test
	void v37UpgradePreservesPendingRejectedAndRawEvidenceWithoutFabricatedCompletion() throws Exception {
		try (var postgres = new PostgreSQLContainer("postgres:17-alpine")) {
			postgres.start();
			migrate(postgres, "37");
			try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
					var sql = connection.createStatement()) {
				sql.executeUpdate("""
						INSERT INTO users (id,email,password_hash,full_name,role,status)
						VALUES (1,'upgrade-owner@example.com','hash','Owner','OWNER','ACTIVE'),
						       (2,'upgrade-customer@example.com','hash','Customer','CUSTOMER','ACTIVE');
						INSERT INTO stadiums (id,owner_id,name,address,city,phone,status)
						VALUES (1,1,'Upgrade','Address','City','+84900000000','ACTIVE');
						INSERT INTO fields (id,stadium_id,name,field_type,status)
						VALUES (1,1,'Field','FIVE_A_SIDE','ACTIVE');
						INSERT INTO bookings (id,booking_code,customer_id,field_id,booking_date,start_time,end_time,
						unit_price,total_price,status,contact_name,contact_phone)
						VALUES (1,'BK-UPGRADE',2,1,DATE '2036-01-01',TIME '08:00',TIME '09:00',
						150000,150000,'PENDING_PAYMENT','Customer','+84900000000');
						INSERT INTO payments (id,booking_id,amount,method,status,provider,payment_reference)
						VALUES (1,1,150000,'VNPAY','PENDING','VNPAY','PAY-UPGRADE');
						INSERT INTO payment_attempts (id,attempt_id,payment_id,provider,merchant_transaction_reference,
						merchant_account_fingerprint,expected_amount,currency,request_ip_address,
						request_created_at,request_expires_at,created_at)
						VALUES (1,'00000000-0000-0000-0000-000000000001',1,'VNPAY','FBUPGRADE',repeat('a',64),
						150000,'VND','127.0.0.1',now(),now()+interval '15 minutes',now());
						INSERT INTO payment_provider_events (event_id,provider,event_fingerprint,attempt_id,payment_id,
						merchant_account_fingerprint,merchant_transaction_reference,provider_transaction_id,
						amount,currency,signature_verified,verification_status,normalized_result,effect_status,
						canonical_payload_hash,first_received_at,last_received_at)
						VALUES ('00000000-0000-0000-0000-000000000010','VNPAY',repeat('b',64),1,1,repeat('a',64),
						'FBUPGRADE','900001',150000,'VND',true,'VERIFIED','SUCCESS','PENDING_S2_03',repeat('b',64),now(),now());
						INSERT INTO payment_provider_events (event_id,provider,event_fingerprint,signature_verified,
						verification_status,normalized_result,rejection_reason,effect_status,canonical_payload_hash,
						first_received_at,last_received_at)
						VALUES ('00000000-0000-0000-0000-000000000020','VNPAY',repeat('c',64),false,'REJECTED',
						'UNKNOWN','INVALID_SIGNATURE','NOT_APPLICABLE',repeat('c',64),now(),now());
						INSERT INTO payment_provider_event_raw_evidence (event_id,redacted_payload,payload_sha256,retained_at,purge_after)
						VALUES ('00000000-0000-0000-0000-000000000010','[REDACTED]',repeat('d',64),now(),now()+interval '180 days');
						""");
				String before = scalar(sql, "SELECT string_agg(row_to_json(e)::text,',' ORDER BY event_id) FROM payment_provider_events e");
				migrate(postgres, null);
				assertThat(scalar(sql, "SELECT count(*) FROM online_payment_completions")).isEqualTo("0");
				assertThat(scalar(sql, "SELECT count(*) FROM payment_provider_events WHERE applied_event_id IS NULL AND effect_completed_at IS NULL")).isEqualTo("2");
				assertThat(scalar(sql, "SELECT count(*) FROM payment_provider_event_raw_evidence WHERE redacted_payload = '[REDACTED]'")).isEqualTo("1");
				assertThat(scalar(sql, "SELECT string_agg((to_jsonb(e) - ARRAY['applied_event_id','effect_completed_at','last_effect_attempt_at','effect_failure_code'])::text,',' ORDER BY event_id) FROM payment_provider_events e"))
						.isEqualTo(normalizeJson(sql, before));
				assertThatThrownBy(() -> sql.executeUpdate("UPDATE payment_provider_events SET signature_verified = true WHERE verification_status = 'REJECTED'"))
						.hasMessageContaining("provider observation is immutable");
				assertThatThrownBy(() -> sql.executeUpdate("UPDATE payment_provider_events SET effect_status = 'APPLIED', applied_event_id = event_id, effect_completed_at = now() WHERE verification_status = 'VERIFIED'"))
						.hasMessageContaining("fk_provider_effect_completion");
				assertThat(scalar(sql, "SELECT effect_status FROM payment_provider_events WHERE verification_status = 'VERIFIED'"))
						.isEqualTo("PENDING_S2_03");
			}
		}
	}

	private String normalizeJson(java.sql.Statement sql, String json) throws Exception {
		// Compare JSON semantically despite row_to_json/jsonb key ordering.
		try (var prepared = sql.getConnection().prepareStatement("SELECT string_agg(value::text,',' ORDER BY value->>'event_id') FROM jsonb_array_elements(?::jsonb)")) {
			prepared.setString(1, "[" + json + "]");
			try (var result = prepared.executeQuery()) { result.next(); return result.getString(1); }
		}
	}

	private String scalar(java.sql.Statement sql, String query) throws Exception {
		try (var result = sql.executeQuery(query)) { result.next(); return result.getString(1); }
	}

	private void migrate(PostgreSQLContainer postgres, String target) {
		var configuration = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
				.locations("classpath:db/migration");
		if (target != null) configuration.target(target);
		configuration.load().migrate();
	}
}
