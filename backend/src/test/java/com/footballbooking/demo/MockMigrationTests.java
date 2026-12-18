package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;
import java.nio.file.*;
import java.sql.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

class MockMigrationTests {
    @Test void lateV39CannotBeSilentlyDeliveredAfterV41() throws Exception {
        Path migrations=Files.createTempDirectory("bd02-migration-order-");
        try(var pg=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("migration_order_local")) {
            try(var files=Files.list(Path.of("src/main/resources/db/migration"))) {
                for(Path p:files.toList()) if(!p.getFileName().toString().startsWith("V39__")) Files.copy(p,migrations.resolve(p.getFileName()));
            }
            pg.start();
            String location="filesystem:"+migrations.toString().replace('\\','/');
            Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).locations(location).load().migrate();
            Path v39=Path.of("src/main/resources/db/migration/V39__booking_completion_worker.sql");
            if(Files.exists(v39)) {
                Files.copy(v39,migrations.resolve(v39.getFileName()));
                assertThatThrownBy(() -> Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).locations(location).load().migrate())
                    .hasMessageContaining("39");
            } else {
                // Commit-only checkout: harmless migration models delivery of a previously absent lower version.
                Files.writeString(migrations.resolve("V39__late_delivery_probe.sql"),"SELECT 1;");
                assertThatThrownBy(() -> Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).locations(location).load().migrate())
                    .hasMessageContaining("39");
            }
        } finally {
            try(var files=Files.list(migrations)){for(Path p:files.toList())Files.delete(p);}
            Files.delete(migrations);
        }
    }
    @Test void freshAndUpgradeAreAdditiveAndPreserveVnPayEvidence() throws Exception {
        for(boolean upgrade : new boolean[]{false,true}) {
            try(var pg=new PostgreSQLContainer("postgres:17-alpine").withDatabaseName("football_booking_demo_migration").withUsername("football_booking_demo")) {
                pg.start();
                try(var c=DriverManager.getConnection(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword());var s=c.createStatement()) {
                    s.execute(Files.readString(Path.of("../scripts/demo/bootstrap-marker.sql")));
                    var config=Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).baselineOnMigrate(true).baselineVersion("0");
                    config.target(upgrade?"40":"41").load().migrate();
                    if(upgrade) {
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
                        String before=snapshot(s);
                        Flyway.configure().dataSource(pg.getJdbcUrl(),pg.getUsername(),pg.getPassword()).load().migrate();
                        assertThat(snapshot(s)).isEqualTo(before);
                        assertThatThrownBy(() -> s.execute("UPDATE payment_attempts SET provider='MOCK'" )).hasMessageContaining("immutable");
                        assertThatThrownBy(() -> s.execute("INSERT INTO payment_attempts(attempt_id,payment_id,provider,merchant_transaction_reference,merchant_account_fingerprint,expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at) SELECT '00000000-0000-0000-0000-000000000002',payment_id,'MOCK','FB-REJECT',merchant_account_fingerprint,expected_amount,currency,request_ip_address,request_created_at,request_expires_at,created_at FROM payment_attempts LIMIT 1")).hasMessageContaining("check constraint");
                    }
                    assertThat(value(s,"SELECT count(*) FROM mock_payment_events")).isEqualTo("0");
                    assertThat(value(s,"SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank DESC LIMIT 1")).isEqualTo("41");
                    // Existing explicit policy seed still requires marker, owner and stadium; never inserts defaults.
                    assertThat(value(s,"SELECT count(*) FROM stadium_cancellation_policies")).isEqualTo("0");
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
        for(String t: java.util.List.of("bookings","payments","payment_attempts","payment_provider_events","online_payment_completions","booking_status_history"))
            b.append(value(s,"SELECT coalesce(jsonb_agg(to_jsonb(t))::text,'[]') FROM "+t+" t"));
        return b.toString();
    }
    String value(Statement s,String query) throws Exception {try(var r=s.executeQuery(query)){r.next();return r.getString(1);}}
}
