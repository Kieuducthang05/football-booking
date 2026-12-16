package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;
import java.net.URI;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.fasterxml.jackson.databind.*;
import org.springframework.context.ApplicationContext;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "server.address=127.0.0.1", "app.payment.mock.enabled=true", "app.payment.mock.refund-delay-ms=3600000", "app.auth.jwt-secret=test-only-jwt-secret-with-at-least-32-bytes",
    "app.security.login-rate-limit.enabled=false", "app.payment.online-effect-retry-delay-ms=3600000",
    "app.booking.expiry.delay-ms=3600000", "app.booking.expiry.batch-size=2", "app.booking.completion.delay-ms=3600000"})
@ActiveProfiles("demo")
@org.springframework.context.annotation.Import(DemoHttpFixture.ClockConfig.class)
abstract class DemoHttpFixture {
    static final PostgreSQLContainer PG = new PostgreSQLContainer("postgres:17-alpine")
        .withDatabaseName("football_booking_demo_checkout").withUsername("football_booking_demo").withPassword("demo-test-only");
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
        volatile java.time.Instant now=java.time.Instant.now();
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
            """);
        customer=login(2); foreign=login(3); owner=login(1); admin=login(4);
    }
    String login(int id) throws Exception {
        var r=call("POST","/api/auth/login",null,"{\"email\":\"demo"+id+"@example.com\",\"password\":\"Demo-password-123!\"}");
        assertThat(r.statusCode()).as(r.body()).isEqualTo(200);
        return json.readTree(r.body()).path("accessToken").asText();
    }
    HttpResponse<String> call(String method,String path,String token,String body) throws Exception {
        return call(method,path,token,body,null);
    }
    HttpResponse<String> call(String method,String path,String token,String body,String preview) throws Exception {
        var b=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));
        if(path.equals("/api/bookings")) b.header("Idempotency-Key",UUID.randomUUID().toString());
        if(preview!=null) b.header("Cancellation-Preview",preview);
        if(token!=null) b.header("Authorization","Bearer "+token);
        if(body!=null) b.header("Content-Type","application/json");
        return http.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    String path="/api/demo/payments/1/observations";
    String cmd(String outcome,String key,String retry) { return "{\"outcome\":\""+outcome+"\",\"commandKey\":\""+key+"\""+(retry==null?"":",\"retryOf\":\""+retry+"\"")+"}"; }

    void publishSlots() {
        db.execute("""
            INSERT INTO stadium_cancellation_policies(stadium_id,version,created_by,created_at,tiers)
            VALUES(1,1,1,now(),'[{"cutoffMinutes":0,"refundPercentage":0},{"cutoffMinutes":60,"refundPercentage":50}]');
            INSERT INTO field_slot_plans(id,field_id,name,duration_minutes,break_minutes,window_start_time,
                window_end_time,effective_from,status) VALUES(1,1,'Demo',60,0,'06:00','19:00',CURRENT_DATE,'PUBLISHED');
            INSERT INTO field_slot_plan_days(slot_plan_id,day_of_week)
            SELECT 1,upper(trim(to_char(CURRENT_DATE+n,'Day'))) FROM generate_series(1,7) n;
            INSERT INTO field_slot_templates(id,slot_plan_id,start_time,end_time,price_amount,display_order)
            SELECT n,1,make_time(5+n,0,0),make_time(6+n,0,0),150000,n FROM generate_series(1,12) n;
            """);
    }

    String date() {
        return java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).plusDays(5).toString();
    }
}
