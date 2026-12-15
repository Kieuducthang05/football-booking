package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import com.footballbooking.payment.application.PaymentGateway;
import com.footballbooking.payment.infrastructure.vnpay.VnPayPaymentGateway;

class MockObservationHttpTests extends DemoHttpFixture {
    @BeforeEach void legacyObservationOnlyFixture() {
        db.execute("""
            INSERT INTO bookings(id,booking_code,customer_id,field_id,booking_date,start_time,end_time,unit_price,total_price,status,contact_name,contact_phone,expires_at,start_at,end_at,temporal_snapshot_provenance)
            VALUES(1,'BK-MOCK',2,1,CURRENT_DATE+7,'08:00','09:00',150000,150000,'PENDING_PAYMENT','Demo','+84900000000',now()+interval '10 minutes',now()+interval '7 days',now()+interval '7 days 1 hour','NATIVE');
            INSERT INTO payments(id,booking_id,amount,method,provider,status,payment_reference) VALUES(1,1,150000,'MOCK','MOCK','PENDING','MOCK-TEST');
            """);
    }

    @Test void actualHttpLoginCapabilitiesOpenApiAndIsolation() throws Exception {
        var c=call("GET","/api/capabilities",null,null);
        assertThat(c.statusCode()).isEqualTo(200);
        assertThat(c.body()).contains("\"mockObservations\":true","\"mockCheckout\":true","MOCK");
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
