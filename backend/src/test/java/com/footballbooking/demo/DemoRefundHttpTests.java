package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.OptionalLong;
import java.util.concurrent.*;
import java.util.function.IntFunction;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class DemoRefundHttpTests extends DemoHttpFixture {
    @Autowired DemoRefundStore store;
    @Autowired DemoRefundWorker worker;
    @Autowired TransactionTemplate tx;
    long booking, payment, id;
    String job = "/api/demo/jobs/refund/run";
    String success = cmd("ACK_SUCCESS","success_01",null);
    String cash = """
        {"commandKey":"cash-key-01","reference":"receipt-123"}
        """;

    @BeforeEach void setup() {
        publishSlots();
    }

    String request(String method, String route, String token, String body, int status) throws Exception {
        var response = call(method,route,token,body);
        assertThat(response.statusCode()).as(route+" "+response.body()).isEqualTo(status);
        return response.body();
    }

    String get(String route, String token, int status) throws Exception {
        return request("GET",route,token,null,status);
    }

    String post(String route, String token, String body, int status) throws Exception {
        return request("POST",route,token,body,status);
    }

    String state() { return "/api/demo/refunds/"+id; }
    String observations() { return state()+"/observations"; }
    String ack() { return "/api/owner/refunds/"+id+"/acknowledge-cash"; }
    String ownerList() { return "/api/owner/bookings/"+booking+"/payments"; }

    void create(boolean offline) throws Exception {
        var body = """
            {"fieldId":1,"slotTemplateId":1,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"%s}
            """.formatted(date(),offline ? ",\"customerId\":2" : "");
        var result = post(offline ? "/api/owner/bookings" : "/api/bookings",offline ? owner : customer,body,201);
        booking = json.readTree(result).path("id").asLong();
        if (!offline) post("/api/demo/bookings/"+booking+"/checkout",customer,cmd("SUCCESS","checkout_1",null),200);
        payment = db.queryForObject("SELECT id FROM payments WHERE booking_id=?",Long.class,booking);
    }

    OptionalLong reserve(long target, String key) {
        return tx.execute(t -> store.reserve(booking,payment,target,key));
    }

    void mock() throws Exception {
        create(false);
        id = reserve(75000,"order").orElseThrow();
    }

    int count(String table) {
        return db.queryForObject("SELECT count(*) FROM "+table,Integer.class);
    }

    @Test void zeroWrongSourceAndOuterRollbackReserveNothing() throws Exception {
        create(false);
        assertThat(reserve(0,"zero")).isEmpty();
        assertThatThrownBy(() -> reserve(150001,"over")).hasMessageContaining("REFUND_TARGET_INVALID");
        assertThatThrownBy(() -> reserve(-1,"negative")).hasMessageContaining("REFUND_TARGET_INVALID");
        assertThatThrownBy(() -> store.reserve(booking,payment,1,"no-tx"))
            .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
        assertThatThrownBy(() -> tx.executeWithoutResult(t -> store.reserve(booking+10,payment,1,"wrong")))
            .isInstanceOf(com.footballbooking.common.exception.ResourceNotFoundException.class);
        tx.executeWithoutResult(t -> {
            assertThat(store.reserve(booking,payment,50000,"rollback")).isPresent();
            assertThat(count("demo_refund_jobs")).isOne();
            assertThatThrownBy(worker::run).isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);
            t.setRollbackOnly();
        });
        for (String table : List.of("refunds","demo_refund_jobs","demo_refund_intents")) assertThat(count(table)).isZero();
        db.update("""
            INSERT INTO payments(booking_id,amount,method,provider,status,payment_reference,paid_at)
            VALUES(?,150000,'VNPAY','VNPAY','PAID','TEST-VN',now()),(?,150000,'CASH',NULL,'PAID','TEST-CASH',now()),
                  (?,150000,'MOCK','MOCK','PAID','TEST-NO-EVIDENCE',now())
            """,booking,booking,booking);
        for (long p : db.queryForList("SELECT id FROM payments WHERE id<>?",Long.class,payment))
            assertThatThrownBy(() -> tx.executeWithoutResult(t -> store.reserve(booking,p,500,"bad")))
                .hasMessageContaining("REFUND_PAID_SOURCE_INVALID");
        assertThat(count("refunds")).isZero();
    }

    private <T> List<T> race(int n, IntFunction<Callable<T>> task) throws Exception {
        var barrier = new CyclicBarrier(n);
        try (var pool = Executors.newFixedThreadPool(n)) {
            var futures = new java.util.ArrayList<Future<T>>();
            for (int i=0;i<n;i++) {
                var action = task.apply(i);
                futures.add(pool.submit(() -> {
                    barrier.await(10,TimeUnit.SECONDS);
                    return action.call();
                }));
            }
            var results = new java.util.ArrayList<T>();
            for (var f : futures) results.add(f.get(20,TimeUnit.SECONDS));
            return results;
        }
    }

    @Test void concurrentTargetsSameKeyAndCompetingWorkersCannotMultiplyMoney() throws Exception {
        create(false);
        var first = race(6,i -> () -> reserve(10000,"same").orElseThrow());
        assertThat(first).containsOnly(first.getFirst());
        id = first.getFirst();
        assertThatThrownBy(() -> reserve(150000,"same")).hasMessageContaining("REFUND_KEY_CONFLICT");
        for (int round=1;round<=10;round++) {
            int target = 10000 + round*14000;
            race(5,i -> () -> reserve(target-i*1000,"round-"+target+"-"+i));
            assertThat(db.queryForObject("SELECT sum(amount) FROM refunds",Long.class)).isEqualTo(target);
        }
        int total = count("refunds");
        assertThat(worker.run().processed()).isEqualTo(Math.min(total,20));
        for (int left=total-20;left>0;left-=20)
            assertThat(worker.run().processed()).isEqualTo(Math.min(left,20));
        var replies = race(4,i -> () -> post(observations(),admin,success,200));
        assertThat(replies).containsOnly(replies.getFirst());
        assertThat(race(4,i -> () -> worker.run().processed())).containsExactlyInAnyOrder(1,0,0,0);
        assertThat(count("demo_refund_applications")).isOne();
        assertThat(count("refunds WHERE status='REFUNDED' AND version=1")).isOne();
        assertThat(reserve(150000,"more")).isEmpty();
        assertThatThrownBy(() -> db.update("""
            INSERT INTO refunds(payment_id,original_paid_amount,amount,method,provider,status,attempt_reference)
            VALUES(?,150000,1,'MOCK','MOCK','REFUND_PENDING','EXTRA')
            """,payment)).hasMessageContaining("capacity exceeded");
    }

    @Test void boundedBatchAndTechnicalRetryExhaustionDoNotLoseCapacity() throws Exception {
        create(false);
        for (int i=1;i<=21;i++) reserve(i*1000,"batch-"+i);
        assertThat(worker.run().processed()).isEqualTo(20);
        assertThat(count("demo_refund_jobs")).isOne();
        db.execute("ALTER TABLE demo_refund_dispatches ADD CONSTRAINT test_fault CHECK(false) NOT VALID");
        try {
            for (int i=0;i<5;i++) {
                assertThat(worker.run().failed()).isOne();
                assertThat(worker.run().failed()).isZero();
                clock.now=clock.now.plusSeconds(5L << i);
            }
            assertThat(worker.run().failed()).isZero();
        } finally {
            db.execute("ALTER TABLE demo_refund_dispatches DROP CONSTRAINT test_fault");
        }
        assertThat(count("demo_refund_jobs WHERE failures=5")).isOne();
        assertThat(count("refunds WHERE status='REFUND_PENDING'")).isEqualTo(21);
        assertThat(reserve(21000,"duplicate")).isEmpty();
    }

    @Test void adminGuardAndOwnedQueries() throws Exception {
        mock();
        assertThat(get("/api/capabilities",null,200)).contains("\"mockRefunds\":true","\"cashRefundAcknowledgement\":true");
        assertThat(get("/v3/api-docs",null,200)).contains("/api/demo/refunds/{id}/observations",job,
            "/api/owner/refunds/{id}/acknowledge-cash","REFUND_RETRY_INVALID");
        post(observations(),null,success,401);
        post(job,null,null,401);
        get(state(),null,401);
        for (var token : List.of(customer,owner,foreign)) {
            post(observations(),token,success,403);
            post(job,token,null,403);
            get(state(),token,403);
        }
        get("/api/demo/refunds/999999",admin,404);
        post(ack(),owner,cash,409);
        post(observations(),admin,success,409);
        for (String body : List.of("{}",cmd("CASH_ACK","command_1",null),cmd("ACK_SUCCESS","short",null),
                success.replace("}",",\"amount\":1}"),success.replace("}",",\"status\":\"REFUNDED\"}")))
            post(observations(),admin,body,400);
        assertThat(count("demo_refund_events")).isZero();
        for (String view : List.of(get("/api/payments/"+payment,customer,200),get(ownerList(),owner,200)))
            assertThat(view).contains("REFUND_PENDING","75000","MOCK");
        get("/api/payments/"+payment,foreign,404);
    }

    @Test void failureTimeoutAndExplicitRetryKeepTheSameObligation() throws Exception {
        mock();
        assertThat(post(job,admin,null,200)).contains("\"processed\":1");
        var initial = get(state(),admin,200);
        assertThat(initial).contains("\"dispatched\":true","REFUND_PENDING");
        var key = json.readTree(initial).path("intentKey").asText();
        String retry = null;
        for (String outcome : List.of("FAILURE","TIMEOUT","ACK_SUCCESS")) {
            var body = cmd(outcome,"command_"+outcome,retry);
            var receipt = post(observations(),admin,body,200);
            assertThat(post(observations(),admin,body,200)).isEqualTo(receipt);
            post(observations(),admin,cmd("TIMEOUT","different",retry),409);
            retry = json.readTree(receipt).path("eventId").asText();
            post(observations(),admin,cmd("ACK_SUCCESS","too_soon",retry),409);
            assertThat(count("refunds WHERE acknowledged_at IS NOT NULL")).isZero();
            assertThat(worker.run().processed()).isOne();
            assertThat(worker.run().processed()).isZero();
            assertThat(post(observations(),admin,body,200)).isEqualTo(receipt);
            assertThat(reserve(75000,"additional")).isEmpty();
            assertThat(reserve(75000,"order")).hasValue(id);
            assertThat(get(state(),admin,200)).contains(key,retry);
            if (!outcome.equals("ACK_SUCCESS")) {
                assertThat(get("/api/payments/"+payment,login(2),200)).doesNotContain("REFUNDED")
                    .contains(outcome.equals("FAILURE") ? "REFUND_FAILED" : "NEEDS_REVIEW");
                post(observations(),admin,cmd("ACK_SUCCESS","no_retry",null),409);
            }
        }
        post(observations(),admin,cmd("TIMEOUT","command_FAILURE",null),409);
        post(observations(),admin,cmd("TIMEOUT","new_attempt",retry),409);
        assertThat(count("refunds WHERE status='REFUNDED' AND provider_reference=attempt_reference AND version=3")).isOne();
        assertThat(count("payments WHERE status='PAID'")).isOne();
        assertThat(count("demo_refund_events")).isEqualTo(3);
        assertThat(count("demo_refund_applications")).isEqualTo(3);
        assertThat(count("payment_provider_events")).isZero();
        assertThat(reserve(150000,"balance")).isPresent();
        assertThat(count("refunds WHERE amount=75000")).isEqualTo(2);
        for (String table : List.of("demo_refund_events","demo_refund_intents","demo_refund_dispatches","demo_refund_applications"))
            assertThatThrownBy(() -> db.update("DELETE FROM "+table)).hasMessageContaining("immutable");
        assertThatThrownBy(() -> db.update("UPDATE refunds SET status='REFUND_PENDING' WHERE status='REFUNDED'"))
            .hasMessageContaining("immutable");
    }

    @Test void onlyOwnerOfOfflinePaidStadiumCanAcknowledgeOnce() throws Exception {
        create(true);
        assertThatThrownBy(() -> reserve(50000,"before-paid")).hasMessageContaining("REFUND_PAID_SOURCE_INVALID");
        request("PATCH","/api/owner/payments/"+payment+"/paid",owner,null,200);
        id = reserve(50000,"offline").orElseThrow();
        db.update("UPDATE users SET role='OWNER' WHERE id=3");
        String other = login(3);
        get(ownerList(),other,404);
        post(ack(),other,cash,404);
        post(ack(),null,cash,401);
        post(ack(),customer,cash,403);
        post(ack(),admin,cash,403);
        post(ack(),owner,cash.replace("}",",\"amount\":1}"),400);
        post(ack(),owner,cash.replace("receipt-123"," "),400);
        post(observations(),admin,success,409);
        get(state(),admin,409);
        assertThat(worker.run().processed()).isZero();
        assertThat(count("demo_refund_events")).isZero();
        var replies = race(3,i -> () -> post(ack(),owner,cash,200));
        assertThat(replies).containsOnly(replies.getFirst());
        assertThat(replies.getFirst()).contains("50000","CASH_ACK","VND");
        post(ack(),owner,cash.replace("123","456"),409);
        post(ack(),owner,cash.replace("key-01","key-02"),409);
        post(ack(),other,cash,404);
        assertThat(count("demo_refund_events WHERE actor_id=1 AND cash_reference='receipt-123'")).isOne();
        assertThat(count("refunds WHERE provider IS NULL AND provider_reference IS NULL AND version=1 AND status='REFUNDED'")).isOne();
        assertThat(get(ownerList(),owner,200)).contains("CASH-ACK-","REFUNDED");
        assertThat(get("/api/payments/"+payment,customer,200)).contains("REFUNDED","50000").doesNotContain("receipt-123");
    }

    @Test void failedEffectRollsBackThenNewApplicationResumesCommittedEvidence() throws Exception {
        // Ensure retry is due on the fresh server's system clock regardless of startup speed.
        clock.now = clock.now.minusSeconds(30);
        mock();
        assertThat(worker.run().processed()).isOne();
        var receipt = post(observations(),admin,success,200);
        db.execute("ALTER TABLE refunds ADD CONSTRAINT test_fault CHECK(status<>'REFUNDED')");
        try {
            assertThat(worker.run().failed()).isOne();
            assertThat(count("demo_refund_applications")).isZero();
            assertThat(count("demo_refund_jobs WHERE failures=1")).isOne();
            assertThat(count("refunds WHERE version=0 AND status='REFUND_PENDING'")).isOne();
            assertThat(worker.run().processed()).isZero();
        } finally {
            db.execute("ALTER TABLE refunds DROP CONSTRAINT test_fault");
        }
        assertThatThrownBy(() -> db.update("""
            UPDATE refunds SET status='REFUNDED',provider_reference=attempt_reference,evidence_reference='x',acknowledged_at=now()
            """)).hasMessageContaining("Missing demo refund acknowledgement");
        reserve(150000,"new-intent");
        try (var fresh = org.springframework.boot.SpringApplication.run(
                com.footballbooking.FootballBookingApiApplication.class, "--spring.profiles.active=demo",
                "--server.port=0","--server.address=127.0.0.1","--app.payment.mock.enabled=true",
                "--app.payment.mock.refund-delay-ms=3600000","--app.admin.email=demo4@example.com",
                "--app.auth.jwt-secret=restart-only-jwt-secret-with-at-least-32-bytes",
                "--spring.datasource.url="+PG.getJdbcUrl().split("\\?")[0],
                "--spring.datasource.username="+PG.getUsername(),"--spring.datasource.password="+PG.getPassword())) {
            port = fresh.getEnvironment().getRequiredProperty("local.server.port",Integer.class);
            admin = login(4);
            assertThat(post(job,admin,null,200)).contains("\"processed\":2");
            assertThat(post(observations(),admin,success,200)).isEqualTo(receipt);
            assertThat(get(state(),admin,200)).contains("REFUNDED");
            assertThat(count("demo_refund_dispatches")).isEqualTo(2);
            assertThat(count("demo_refund_applications")).isOne();
            assertThat(count("demo_refund_jobs")).isZero();
        }
    }
}
