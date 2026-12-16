package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;
import java.nio.file.*;
import java.sql.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

class MockMigrationTests {
    @Test void lateV39CannotBeSilentlyDeliveredAfterV43() throws Exception {
        Path migrations=Files.createTempDirectory("bd02-migration-order-");
        try(var pg=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("migration_order_local")) {
            try(var files=Files.list(Path.of("src/main/resources/db/migration"))) {
                for(Path p:files.toList()) if(!p.getFileName().toString().startsWith("V39__")) Files.copy(p,migrations.resolve(p.getFileName()));
            }
            pg.start();
            String location="filesystem:"+migrations.toString().replace('\\','/');
            Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).locations(location).load().migrate();
            Files.copy(Path.of("src/test/resources/legacy-s207/V39__booking_completion_worker.sql"),migrations.resolve("V39__booking_completion_worker.sql"));
            assertThatThrownBy(() -> Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).locations(location).load().migrate())
                .hasMessageContaining("39");
        } finally {
            try(var files=Files.list(migrations)){for(Path p:files.toList())Files.delete(p);}
            Files.delete(migrations);
        }
    }
    @Test void legacyV41IsRejectedBeforeAnyMigrationOrHistoryChange() throws Exception {
        try(var pg=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("football_booking_demo_legacy41").withUsername("football_booking_demo")) {
            pg.start();
            try(var c=DriverManager.getConnection(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());var s=c.createStatement()) {
                s.execute(Files.readString(Path.of("../scripts/demo/bootstrap-marker.sql")));
                Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword())
                    .locations("classpath:db/migration","classpath:legacy-bd02").baselineOnMigrate(true).baselineVersion("0").target("41").load().migrate();
                String history=value(s,"SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank)::text FROM flyway_schema_history h");
                assertThatThrownBy(() -> Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).load().migrate())
                    .hasMessageContaining("applied migration not resolved locally: 41");
                assertThat(value(s,"SELECT jsonb_agg(to_jsonb(h) ORDER BY installed_rank)::text FROM flyway_schema_history h")).isEqualTo(history);
                assertThat(value(s,"SELECT to_regclass('booking_completion_attempts') IS NULL")).isEqualTo("t");
            }
        }
    }
    @Test void freshAndUpgradeAreAdditiveAndPreserveVnPayEvidence() throws Exception {
        for(String baseline : new String[]{"fresh","40","42"}) {
            try(var pg=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("football_booking_demo_migration").withUsername("football_booking_demo")) {
                pg.start();
                try(var c=DriverManager.getConnection(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());var s=c.createStatement()) {
                    s.execute(Files.readString(Path.of("../scripts/demo/bootstrap-marker.sql")));
                    var config=Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).baselineOnMigrate(true).baselineVersion("0");
                    config.target(baseline.equals("fresh")?"47":baseline).load().migrate();
                    if(!baseline.equals("fresh")) {
                        s.execute("""
                            INSERT INTO users(id,email,password_hash,full_name,role,status) VALUES(1,'o@demo.test','hash','Owner','OWNER','ACTIVE'),(2,'c@demo.test','hash','Customer','CUSTOMER','ACTIVE');
                            INSERT INTO stadiums(id,owner_id,name,address,city,phone,status) VALUES(1,1,'Demo','Local','City','+84900000000','ACTIVE');
                            INSERT INTO fields(id,stadium_id,name,field_type,status) VALUES(1,1,'F','FIVE_A_SIDE','ACTIVE');
                            INSERT INTO bookings(id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
                            VALUES(1,'BK-UPGRADE',2,1,CURRENT_DATE+7,'08:00','09:00',150000,150000,'CONFIRMED','Customer','+84900000000');
                            INSERT INTO payments(id,booking_id,amount,method,provider,status,payment_reference,provider_transaction_id,paid_at)
                            VALUES(1,1,150000,'VNPAY','VNPAY','PAID','PAY-ORIGINAL','VNPAY-ORIGINAL',now());
                            INSERT INTO payment_attempts(attempt_id,payment_id,provider,merchant_transaction_reference,merchant_account_fingerprint,expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at)
                            VALUES('00000000-0000-0000-0000-000000000001',1,'VNPAY','FB-UPGRADE',repeat('a',64),150000,'VND','127.0.0.1',now(),now()+interval '10 minutes',now());
                            """);
                                                s.execute("""
                            INSERT INTO booking_status_history(booking_id,old_status,new_status,actor_type,transition_source,correlation_id,reason)
                            VALUES(1,'PENDING_PAYMENT','CONFIRMED','SYSTEM','VERIFIED_PAYMENT_CALLBACK','migration-evidence','Verified fixture');
                            INSERT INTO stadium_cancellation_policies(stadium_id,version,created_by,created_at,tiers)
                            VALUES(1,1,1,now(),'[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":60,"refundPercentage":50}]');
                            INSERT INTO payment_provider_events(event_id,provider,event_fingerprint,attempt_id,payment_id,merchant_account_fingerprint,merchant_transaction_reference,provider_transaction_id,amount,currency,signature_verified,verification_status,normalized_result,effect_status,canonical_payload_hash,first_received_at,last_received_at,applied_event_id,effect_completed_at)
                            SELECT '00000000-0000-0000-0000-000000000010','VNPAY',repeat('b',64),id,1,repeat('a',64),'FB-UPGRADE','VNPAY-ORIGINAL',150000,'VND',true,'VERIFIED','SUCCESS','APPLIED',repeat('b',64),now(),now(),'00000000-0000-0000-0000-000000000010',now() FROM payment_attempts;
                            INSERT INTO online_payment_completions(payment_id,booking_id,applied_event_id,provider,merchant_account_fingerprint,provider_transaction_id,completed_at)
                            VALUES(1,1,'00000000-0000-0000-0000-000000000010','VNPAY',repeat('a',64),'VNPAY-ORIGINAL',now());
                            INSERT INTO payment_provider_event_raw_evidence(event_id,redacted_payload,payload_sha256,retained_at,purge_after)
                            VALUES('00000000-0000-0000-0000-000000000010','[REDACTED]',repeat('d',64),now(),now()+interval '180 days');
                            """);
                        if(baseline.equals("40")) {
                            String before42=snapshot(s);
                            Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).target("42").load().migrate();
                            assertThat(snapshot(s)).isEqualTo(before42);
                        }
                        s.execute("INSERT INTO booking_completion_attempts VALUES(1,now(),'SKIPPED','UNKNOWN_LEGACY',1)");
                        String completionBefore=value(s,"SELECT jsonb_agg(to_jsonb(t))::text FROM booking_completion_attempts t");
                        String before=snapshot(s);
                        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).target("43").load().migrate();
                        assertThat(snapshot(s)).isEqualTo(before);
                        s.execute("""
                            INSERT INTO bookings(id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
                            VALUES(2,'BK-DEMO',2,1,CURRENT_DATE+8,'08:00','09:00',150000,150000,'PENDING_PAYMENT','Customer','+84900000000');
                            INSERT INTO payments(id,booking_id,amount,method,provider,status,payment_reference)
                            VALUES(2,2,150000,'MOCK','MOCK','PENDING','MOCK-V43');
                            INSERT INTO mock_payment_attempts(attempt_id,payment_id,booking_id,amount,customer_id,command_key,created_at)
                            VALUES(gen_random_uuid(),2,2,150000,2,'upgrade43',now());
                            INSERT INTO mock_payment_events(event_id,attempt_id,payment_id,outcome,observed_at)
                            SELECT gen_random_uuid(),attempt_id,2,'TIMEOUT',now() FROM mock_payment_attempts;
                            """);
                        String mockQuery = "SELECT to_jsonb(a)::text || to_jsonb(e)::text FROM mock_payment_attempts a JOIN mock_payment_events e USING(attempt_id)";
                        String oldMock=value(s,mockQuery);
                        assertThat(snapshot(s)).contains("VNPAY-ORIGINAL");
                        String before44=snapshot(s);
                        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).target("44").load().migrate();
                        assertThat(snapshot(s)).isEqualTo(before44);
                        s.execute("INSERT INTO refunds(payment_id,original_paid_amount,amount,method,provider,status,attempt_reference) VALUES(1,150000,50000,'VNPAY','VNPAY','NEEDS_REVIEW','HISTORICAL')");
                        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).target("45").load().migrate();
                        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).target("46").load().migrate();
                        String legacy=value(s,"SELECT to_jsonb(r)::text FROM refunds r");
                        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).load().migrate();
                        assertThat(snapshot(s)).isEqualTo(before44);
                        assertThat(value(s,"SELECT to_jsonb(r)::text FROM refunds r")).isEqualTo(legacy);
                        assertThat(value(s,"SELECT count(*) FROM demo_refund_jobs")).isEqualTo("0");
                        assertThat(value(s,mockQuery)).isEqualTo(oldMock);
                        assertThatThrownBy(() -> s.execute("INSERT INTO mock_payment_completions SELECT event_id,attempt_id,2,2,'SUCCESS',now() FROM mock_payment_events")).hasMessageContaining("foreign key");
                        assertThat(value(s,"SELECT jsonb_agg(to_jsonb(t))::text FROM booking_completion_attempts t")).isEqualTo(completionBefore);
                        assertThatThrownBy(() -> s.execute("UPDATE payment_attempts SET provider='MOCK'" )).hasMessageContaining("immutable");
                        assertThatThrownBy(() -> s.execute("INSERT INTO payment_attempts(attempt_id,payment_id,provider,merchant_transaction_reference,merchant_account_fingerprint,expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at) SELECT '00000000-0000-0000-0000-000000000002',payment_id,'MOCK','FB-REJECT',merchant_account_fingerprint,expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at FROM payment_attempts LIMIT 1")).hasMessageContaining("check constraint");
                    }
                    assertThat(value(s,"SELECT count(*) FROM mock_payment_completions")).isEqualTo("0");
                    assertThat(value(s,"SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1")).isEqualTo("47");
                    assertThat(value(s,"SELECT count(*) FROM cash_collections")).isEqualTo("0");
                    // Existing explicit policy seed still requires marker, owner and stadium; never inserts defaults.
                    assertThat(value(s,"SELECT count(*) FROM stadium_cancellation_policies")).isEqualTo(baseline.equals("fresh")?"0":"1");
                    assertThat(value(s,"SELECT string_agg(version,',' ORDER BY installed_rank) FROM flyway_schema_history WHERE version IN ('38','39','40','41','42','43','44','45','46','47') AND success")).isEqualTo("38,40,42,43,44,45,46,47");
                    var finalFlyway=Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).load();
                    finalFlyway.validate(); assertThat(finalFlyway.migrate().migrationsExecuted).isZero();
                }
            }
        }
    }
    @Test void missingMarkerRefusesMigrationAndBootstrapRefusesOrdinaryDatabase() throws Exception {
        try(var pg=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("ordinary_local_test").withUsername("football_booking_demo")) {
            pg.start();
            var ds=new DriverManagerDataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());
            var strategy=new DemoConfiguration().demoMigrationStrategy(ds);
            assertThatThrownBy(() -> strategy.migrate(Flyway.configure().dataSource(ds).load())).hasMessageContaining("marker");
            try(var c=ds.getConnection();var s=c.createStatement()) {
                assertThatThrownBy(() -> s.execute(Files.readString(Path.of("../scripts/demo/bootstrap-marker.sql")))).hasMessageContaining("pristine dedicated");
                Flyway.configure().dataSource(ds).load().migrate();
                s.execute("""
                    INSERT INTO users(id,email,password_hash,full_name,role,status) VALUES(1,'o@local.test','hash','Owner','OWNER','ACTIVE'),(2,'c@local.test','hash','Customer','CUSTOMER','ACTIVE');
                    INSERT INTO stadiums(id,owner_id,name,address,city,phone,status) VALUES(1,1,'Local','Local','City','+84900000000','ACTIVE');
                    INSERT INTO fields(id,stadium_id,name,field_type,status) VALUES(1,1,'F','FIVE_A_SIDE','ACTIVE');
                    INSERT INTO bookings(id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone)
                    VALUES(1,'BK-NEGATIVE',2,1,CURRENT_DATE+7,'08:00','09:00',150000,150000,'PENDING_PAYMENT','Customer','+84900000000');
                    """);
                assertThatThrownBy(() -> s.execute("INSERT INTO payments(booking_id,amount,method,provider,status,payment_reference) VALUES(1,150000,'MOCK','MOCK','PENDING','MOCK-DENIED')")).hasMessageContaining("dedicated DEMO");
            }
        }
    }
    String snapshot(Statement s) throws Exception {
        StringBuilder b=new StringBuilder();
        for(String t: java.util.List.of("bookings","payments","payment_attempts","payment_provider_events","online_payment_completions","booking_status_history","payment_provider_event_raw_evidence","stadium_cancellation_policies"))
            b.append(value(s,"SELECT coalesce(jsonb_agg(to_jsonb(t))::text,'[]') FROM "+t+" t"));
        return b.toString();
    }
    String value(Statement s,String query) throws Exception {try(var r=s.executeQuery(query)){r.next();return r.getString(1);}}
}
