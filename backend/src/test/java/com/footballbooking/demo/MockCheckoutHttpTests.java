package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;
import java.net.http.HttpResponse;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

class MockCheckoutHttpTests extends DemoHttpFixture {
    String route;
    long booking;
    String success = cmd("SUCCESS","success_001",null);

    @BeforeEach void createOnlineBooking() throws Exception {
        publishSlots();
        create(1);
    }

    void create(int slot) throws Exception {
        var response = call("POST","/api/bookings",customer,"""
            {"fieldId":1,"slotTemplateId":%d,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"}
            """.formatted(slot,date()));
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        booking = json.readTree(response.body()).path("id").asLong();
        route = "/api/demo/bookings/" + booking + "/checkout";
    }

    String post(String body, int status) throws Exception {
        var response = call("POST", route, customer, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        return response.body();
    }

    int count(String table) {
        return db.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    void confirmed(int expected) {
        assertThat(count("mock_payment_completions")).isEqualTo(expected);
        assertThat(count("booking_status_history WHERE new_status='CONFIRMED'")).isEqualTo(expected);
        assertThat(count("""
            mock_payment_completions c JOIN payments p ON p.id=c.payment_id
            JOIN bookings b ON b.id=c.booking_id AND b.id=p.booking_id
            JOIN field_slot_occupancies o ON o.id=b.occupancy_id
            JOIN booking_status_history h ON h.booking_id=b.id AND h.correlation_id='MOCK-EVENT-'||c.event_id
            WHERE h.transition_source='MOCK_PAYMENT_SUCCESS' AND h.actor_type='SYSTEM' AND h.changed_by IS NULL
            AND p.provider_transaction_id='MOCK-'||c.attempt_id AND p.amount=150000 AND p.method='MOCK'
            AND p.provider='MOCK' AND p.status='PAID' AND p.paid_at IS NOT NULL AND b.status='CONFIRMED'
            AND b.customer_id=2 AND o.released_at IS NULL
            """)).isEqualTo(expected);
        assertThat(count("payment_provider_events")).isZero();
        assertThat(count("online_payment_completions")).isZero();
        assertThat(count("payment_attempts")).isZero();
    }

    @Test void principalStrictPayloadAndEqualityBoundary() throws Exception {
        assertThat(call("GET","/v3/api-docs",null,null).body()).contains("/api/demo/bookings/{bookingId}/checkout");
        assertThat(call("POST",route,null,success).statusCode()).isEqualTo(401);
        for (String token : List.of(owner,admin))
            assertThat(call("POST",route,token,success).statusCode()).isEqualTo(403);
        assertThat(call("POST",route,foreign,success).statusCode()).isEqualTo(404);
        for (String extra : List.of("amount","status","paymentId","customerId","clock"))
            post(success.replace("}",",\"" + extra + "\":1}"),400);
        clock.now=db.queryForObject("SELECT expires_at FROM bookings", java.sql.Timestamp.class).toInstant();
        assertThat(post(success,409)).contains("MOCK_PAYMENT_NOT_OPEN");
        assertThat(count("payments")).isZero();
        confirmed(0);
    }

    @Test void failureRetrySuccessReplayAndReload() throws Exception {
        String failure = cmd("FAILURE","failure_001",null);
        var first = json.readTree(post(failure,200));
        var id = first.path("attemptId").asText();
        assertThat(count("payments WHERE status='PENDING'")).isOne();
        assertThat(count("bookings WHERE status='PENDING_PAYMENT'")).isOne();
        assertThat(post(success,409)).contains("MOCK_RETRY_INVALID");
        assertThat(post(cmd("SUCCESS","success_001",UUID.randomUUID().toString()),409)).contains("MOCK_RETRY_INVALID");
        String retry = cmd("SUCCESS","success_001",id);
        String paid = post(retry,200);
        assertThat(paid).contains("APPLIED","150000","MOCK","VND",id).doesNotContain("NOT_APPLIED");
        assertThat(post(cmd("TIMEOUT","success_001",id),409)).contains("MOCK_COMMAND_CONFLICT");
        clock.now=clock.now.plusSeconds(601);
        assertThat(post(retry,200)).isEqualTo(paid);
        assertThat(json.readTree(post(failure,200))).isEqualTo(first);
        assertThat(call("GET","/api/demo/payments/"+first.path("paymentId")+"/observations",login(2),null).body())
            .contains(id,"FAILURE","SUCCESS","APPLIED");
        assertThat(count("mock_payment_attempts")).isEqualTo(2);
        assertThat(count("payments")).isOne();
        confirmed(1);
        assertThatThrownBy(() -> db.update("DELETE FROM mock_payment_completions")).hasMessageContaining("immutable");
    }

    @Test void unknownRemainsPendingAcrossNewLoginAndReplay() throws Exception {
        String timeout=cmd("TIMEOUT","timeout_001",null);
        String result=post(timeout,200);
        customer=login(2);
        assertThat(post(timeout,200)).isEqualTo(result);
        assertThat(post(success,409)).contains("MOCK_ATTEMPT_UNRESOLVED");
        assertThat(post(cmd("FAILURE","failure_001",json.readTree(result).path("attemptId").asText()),409))
            .contains("MOCK_ATTEMPT_UNRESOLVED");
        assertThat(count("mock_payment_events WHERE outcome='TIMEOUT'")).isOne();
        assertThat(count("payments WHERE status='PENDING' AND paid_at IS NULL")).isOne();
        assertThat(count("bookings WHERE status='PENDING_PAYMENT'")).isOne();
        confirmed(0);
    }

    @Test void refusesMismatchedAmountBeforeAnyEvidence() throws Exception {
        db.update("""
            INSERT INTO payments(booking_id,amount,method,provider,status,payment_reference)
            VALUES(?,100,'MOCK','MOCK','PENDING','MOCK-BAD-AMOUNT')
            """,booking);
        assertThat(post(success,409)).contains("MOCK_AMOUNT_INVALID");
        assertThat(count("mock_payment_attempts")).isZero();
        confirmed(0);
    }

    @Test void observationOnlySuccessResumesSameEvent() throws Exception {
        var failed = json.readTree(post(cmd("FAILURE","failure_001",null),200));
        String retry = cmd("SUCCESS","success_001",failed.path("attemptId").asText());
        var stored = call("POST","/api/demo/payments/"+failed.path("paymentId")+"/observations",customer,retry);
        assertThat(stored.statusCode()).isEqualTo(200);
        assertThat(stored.body()).contains("NOT_APPLIED");
        confirmed(0);
        String event = json.readTree(stored.body()).path("eventId").asText();
        assertThat(post(retry,200)).contains(event,"APPLIED").doesNotContain("NOT_APPLIED");
        assertThat(count("mock_payment_events")).isEqualTo(2);
        confirmed(1);
    }

    @Test void freshApplicationReadsPaidAndUnknownWithoutCacheOrResubmission() throws Exception {
        String paid = post(success,200);
        String paidRoute = route;
        create(2);
        String unknown = post(cmd("TIMEOUT","unknown_01",null),200);
        // A separate Spring application, HTTP server, connection pool and fresh login on the same test DB.
        try (var fresh = org.springframework.boot.SpringApplication.run(
                com.footballbooking.FootballBookingApiApplication.class, "--spring.profiles.active=demo",
                "--server.port=0", "--server.address=127.0.0.1", "--app.payment.mock.enabled=true",
                "--app.admin.email=demo4@example.com",
                "--app.auth.jwt-secret=restart-only-jwt-secret-with-at-least-32-bytes",
                "--spring.datasource.url="+PG.getJdbcUrl().split("\\?")[0],
                "--spring.datasource.username="+PG.getUsername(), "--spring.datasource.password="+PG.getPassword())) {
            port = fresh.getEnvironment().getRequiredProperty("local.server.port",Integer.class);
            String token = login(2);
            for (String evidence : List.of(paid,unknown)) {
                var expected = json.readTree(evidence);
                var rows = call("GET","/api/demo/payments/"+expected.path("paymentId")+"/observations",token,null);
                assertThat(rows.statusCode()).as(rows.body()).isEqualTo(200);
                assertThat(json.readTree(rows.body()).get(0)).isEqualTo(expected);
            }
            assertThat(call("POST",paidRoute,token,success).body()).isEqualTo(paid);
            assertThat(call("POST",route,token,success).body()).contains("MOCK_ATTEMPT_UNRESOLVED");
        }
        assertThat(count("mock_payment_events")).isEqualTo(2);
        confirmed(1);
    }

    @Test void tenBarrierRacesSameAndDifferentKeys() throws Exception {
        try (var pool=Executors.newFixedThreadPool(2)) {
            for (int i=1; i<=10; i++) {
                if (i>1) create(i);
                String other=i%2==0 ? success : cmd("SUCCESS","success_002",null);
                var barrier=new CyclicBarrier(2);
                var a=pool.submit(() -> race(barrier,success));
                var b=pool.submit(() -> race(barrier,other));
                var ra=a.get(20,TimeUnit.SECONDS);
                var rb=b.get(20,TimeUnit.SECONDS);
                if (other.equals(success)) {
                    assertThat(ra.statusCode()).as(ra.body()).isEqualTo(200);
                    assertThat(rb.body()).isEqualTo(ra.body());
                } else assertThat(List.of(ra.statusCode(),rb.statusCode())).containsExactlyInAnyOrder(200,409);
                assertThat(count("payments")).isEqualTo(i);
                assertThat(count("mock_payment_events")).isEqualTo(i);
                confirmed(i);
            }
        }
    }

    HttpResponse<String> race(CyclicBarrier barrier,String command) throws Exception {
        barrier.await(10,TimeUnit.SECONDS);
        return call("POST",route,customer,command);
    }

    @Test void ledgerFaultRollsBackPaymentHistoryEvidenceAndKeepsClaim() throws Exception {
        db.execute("CREATE FUNCTION fail_ledger() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'ledger fault'; END $$");
        db.execute("CREATE TRIGGER fail_ledger BEFORE INSERT ON mock_payment_completions FOR EACH ROW EXECUTE FUNCTION fail_ledger()");
        try {
            post(success,500);
            assertThat(count("payments")).isZero();
            assertThat(count("mock_payment_attempts")).isZero();
            assertThat(count("mock_payment_events")).isZero();
            assertThat(count("bookings WHERE status='PENDING_PAYMENT'")).isOne();
            assertThat(count("field_slot_occupancies WHERE released_at IS NULL")).isOne();
            confirmed(0);
        } finally {
            db.execute("DROP TRIGGER fail_ledger ON mock_payment_completions");
            db.execute("DROP FUNCTION fail_ledger()");
        }
        post(success,200);
        confirmed(1);
    }
}
