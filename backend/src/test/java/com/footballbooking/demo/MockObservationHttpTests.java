package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.fasterxml.jackson.databind.*;
import com.footballbooking.payment.application.PaymentGateway;
import com.footballbooking.payment.infrastructure.vnpay.VnPayPaymentGateway;
import org.springframework.context.ApplicationContext;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "app.payment.mock.enabled=true", "app.auth.jwt-secret=test-only-jwt-secret-with-at-least-32-bytes",
    "app.security.login-rate-limit.enabled=false", "app.payment.online-effect-retry-delay-ms=3600000",
    "app.booking.completion.delay-ms=3600000"})
@ActiveProfiles("demo")
class MockObservationHttpTests {
    static final PostgreSQLContainer PG = new PostgreSQLContainer("postgres:17-alpine")
        .withDatabaseName("football_booking_demo_bd02").withUsername("football_booking_demo").withPassword("demo-test-only");
    static {
        PG.start();
        try(var c=java.sql.DriverManager.getConnection(PG.getJdbcUrl(),PG.getUsername(),PG.getPassword());var s=c.createStatement()) {
            s.execute(java.nio.file.Files.readString(java.nio.file.Path.of("../scripts/demo/bootstrap-marker.sql")));
        } catch(Exception e) { throw new ExceptionInInitializerError(e); }
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", () -> PG.getJdbcUrl().split("\\?")[0]); r.add("spring.datasource.username",PG::getUsername);
        r.add("spring.datasource.password",PG::getPassword);
    }
    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired PasswordEncoder encoder;
    @Autowired ApplicationContext context;
    @Autowired TestClock clock;
    @org.springframework.boot.test.context.TestConfiguration
    static class ClockConfig {
        @org.springframework.context.annotation.Bean @org.springframework.context.annotation.Primary
        TestClock testClock() { return new TestClock(); }
    }
    static class TestClock extends java.time.Clock {
        java.time.Instant now=java.time.Instant.now();
        public java.time.Instant instant() {return now;}
        public java.time.ZoneId getZone(){return java.time.ZoneOffset.UTC;}
        public java.time.Clock withZone(java.time.ZoneId z){return this;}
    }
    final HttpClient http=HttpClient.newHttpClient();
    final ObjectMapper json=new ObjectMapper();
    String customer,foreign,owner,admin;

    @BeforeEach void fixture() throws Exception {
        clock.now=java.time.Instant.now();
        db.execute("TRUNCATE users CASCADE");
        for(int id=1;id<=4;id++) db.update("INSERT INTO users(id,email,password_hash,full_name,role,status) VALUES(?,?,?,?,?,'ACTIVE')",
            id,"demo"+id+"@example.com",encoder.encode("Demo-password-123!"),"Demo",id==1?"OWNER":id==4?"ADMIN":"CUSTOMER");
        db.execute("""
            INSERT INTO stadiums(id,owner_id,name,address,city,phone,status) VALUES(1,1,'Demo','Local','City','+84900000000','ACTIVE');
            INSERT INTO fields(id,stadium_id,name,field_type,status) VALUES(1,1,'Field','FIVE_A_SIDE','ACTIVE');
            INSERT INTO bookings(id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone,expires_at,start_at,end_at,temporal_snapshot_provenance)
            VALUES(1,'BK-MOCK',2,1,CURRENT_DATE+7,'08:00','09:00',150000,150000,'PENDING_PAYMENT','Demo','+84900000000',now()+interval '10 minutes',now()+interval '7 days',now()+interval '7 days 1 hour','NATIVE');
            INSERT INTO payments(id,booking_id,amount,method,provider,status,payment_reference) VALUES(1,1,150000,'MOCK','MOCK','PENDING','MOCK-TEST');
            """);
        customer=login(2); foreign=login(3); owner=login(1); admin=login(4);
    }
    String login(int id) throws Exception {
        var r=call("POST","/api/auth/login",null,"{\"email\":\"demo"+id+"@example.com\",\"password\":\"Demo-password-123!\"}");
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json.readTree(r.body()).path("accessToken").asText();
    }
    HttpResponse<String> call(String method,String path,String token,String body) throws Exception {
        var b=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));
        if(token!=null) b.header("Authorization","Bearer "+token);
        if(body!=null) b.header("Content-Type","application/json");
        return http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    String path="/api/demo/payments/1/observations";
    String cmd(String outcome,String key,String retry) { return "{\"outcome\":\""+outcome+"\",\"commandKey\":\""+key+"\""+(retry==null?"":",\"retryOf\":\""+retry+"\"")+"}"; }
    @Test void actualHttpLoginCapabilitiesOpenApiAndIsolation() throws Exception {
        var c=call("GET","/api/capabilities",null,null);
        assertThat(c.statusCode()).isEqualTo(200);
        assertThat(c.body()).contains("\"mockObservations\":true","\"mockCheckout\":false","MOCK");
        assertThat(context.getBeansOfType(VnPayPaymentGateway.class)).isEmpty();
        assertThatThrownBy(() -> context.getBean(PaymentGateway.class).merchantAccountFingerprint()).hasMessageContaining("disabled");
        var api=call("GET","/v3/api-docs",null,null);
        assertThat(api.body()).contains("/api/capabilities","/api/demo/payments/{paymentId}/observations").doesNotContain("/api/payments/vnpay/ipn");
        assertThat(call("GET","/api/payments/vnpay/ipn",null,null).statusCode()).isEqualTo(404);
    }
    @Test void authorizationAndStrictPayloadDoNotPersistEvidence() throws Exception {
        assertThat(call("POST",path,null,cmd("SUCCESS","command_001",null)).statusCode()).isEqualTo(401);
        for(String token: List.of(owner,admin)) assertThat(call("POST",path,token,cmd("SUCCESS","command_001",null)).statusCode()).isEqualTo(403);
        assertThat(call("POST",path,foreign,cmd("SUCCESS","command_001",null)).statusCode()).isEqualTo(404);
        assertThat(call("GET",path,foreign,null).statusCode()).isEqualTo(404);
        for(String body:List.of("{}",cmd("BAD","command_001",null),cmd("SUCCESS","short",null),"{\"outcome\":\"SUCCESS\",\"commandKey\":\"command_001\",\"amount\":1}"))
            assertThat(call("POST",path,customer,body).statusCode()).as(body).isEqualTo(400);
        assertThat(db.queryForObject("SELECT count(*) FROM mock_payment_attempts",Integer.class)).isZero();
    }
    @Test void failureRetryReplayAndReadAreDurableWithoutFinancialEffects() throws Exception {
        var first=call("POST",path,customer,cmd("FAILURE","command_001",null)); assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
        var id=json.readTree(first.body()).path("attemptId").asText();
        assertThat(call("POST",path,customer,cmd("FAILURE","command_001",null)).body()).isEqualTo(first.body());
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_001",null)).statusCode()).isEqualTo(409);
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_002",null)).statusCode()).isEqualTo(409);
        var next=call("POST",path,customer,cmd("SUCCESS","command_002",id)); assertThat(next.statusCode()).as(next.body()).isEqualTo(200);
        assertThat(next.body()).contains("NOT_APPLIED","MOCK","150000","VND");
        assertThat(call("GET",path,customer,null).body()).contains(id,json.readTree(next.body()).path("eventId").asText());
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_003",json.readTree(next.body()).path("attemptId").asText())).statusCode()).isEqualTo(409);
        assertThat(db.queryForObject("SELECT status FROM payments WHERE id=1",String.class)).isEqualTo("PENDING");
        assertThat(db.queryForObject("SELECT status FROM bookings WHERE id=1",String.class)).isEqualTo("PENDING_PAYMENT");
        assertThat(db.queryForObject("SELECT count(*) FROM payment_provider_events",Integer.class)).isZero();
        assertThatThrownBy(() -> db.update("UPDATE mock_payment_events SET outcome='SUCCESS'")).hasMessageContaining("immutable");
    }
    @Test void timeoutPreventsNewChargeAndReplaySurvivesExpiry() throws Exception {
        var first=call("POST",path,customer,cmd("TIMEOUT","command_001",null)); assertThat(first.statusCode()).isEqualTo(200);
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_002",null)).statusCode()).isEqualTo(409);
        clock.now=clock.now.plusSeconds(601);
        assertThat(call("POST",path,customer,cmd("TIMEOUT","command_001",null)).body()).isEqualTo(first.body());
        assertThat(call("POST",path,customer,cmd("FAILURE","command_003",null)).statusCode()).isEqualTo(409);
    }
    @Test void rejectsRealPaymentAndExpiredBooking() throws Exception {
        db.update("UPDATE payments SET method='VNPAY',provider='VNPAY' WHERE id=1");
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_001",null)).statusCode()).isEqualTo(409);
        db.update("UPDATE payments SET method='MOCK',provider='MOCK' WHERE id=1");
        clock.now=db.queryForObject("SELECT expires_at FROM bookings WHERE id=1",java.sql.Timestamp.class).toInstant();
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_001",null)).statusCode()).isEqualTo(409);
    }
    @Test void concurrentSameKeyHasOneAttemptAndEvent() throws Exception {
        var pool=Executors.newFixedThreadPool(2); var barrier=new CyclicBarrier(2);
        try {
            Callable<HttpResponse<String>> task=() -> {barrier.await(10,TimeUnit.SECONDS);return call("POST",path,customer,cmd("SUCCESS","command_race",null));};
            var a=pool.submit(task);var b=pool.submit(task); var ra=a.get(20,TimeUnit.SECONDS);var rb=b.get(20,TimeUnit.SECONDS);
            assertThat(ra.statusCode()).isEqualTo(200);assertThat(rb.statusCode()).isEqualTo(200); assertThat(ra.body()).isEqualTo(rb.body());
            assertThat(db.queryForObject("SELECT count(*) FROM mock_payment_events",Integer.class)).isEqualTo(1);
        } finally {pool.shutdownNow();}
    }
    @Test void eventInsertFailureRollsBackAttemptAndRetryUsesSameCommand() throws Exception {
        db.execute("CREATE FUNCTION fail_mock_event_test() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'injected event failure'; END $$");
        db.execute("CREATE TRIGGER fail_mock_event_test BEFORE INSERT ON mock_payment_events FOR EACH ROW EXECUTE FUNCTION fail_mock_event_test()");
        try {
            assertThat(call("POST",path,customer,cmd("SUCCESS","command_rollback",null)).statusCode()).isEqualTo(500);
            assertThat(db.queryForObject("SELECT count(*) FROM mock_payment_attempts",Integer.class)).isZero();
            assertThat(db.queryForObject("SELECT count(*) FROM mock_payment_events",Integer.class)).isZero();
        } finally {
            db.execute("DROP TRIGGER fail_mock_event_test ON mock_payment_events");
            db.execute("DROP FUNCTION fail_mock_event_test()");
        }
        assertThat(call("POST",path,customer,cmd("SUCCESS","command_rollback",null)).statusCode()).isEqualTo(200);
    }
}
