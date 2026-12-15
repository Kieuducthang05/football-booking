package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;

class ExpiryHttpTests extends ExpiryFixture {
    @Test void tenMinuteWindowBoundedScanPaidAndMetrics() throws Exception {
        check(call("POST",JOB,null,null),401);
        for (String user : List.of(customer,owner)) check(call("POST",JOB,user,null),403);
        assertThat(call("GET","/v3/api-docs",null,null).body()).contains(JOB,"attemptId");
        var meters = context.getBean(MeterRegistry.class);
        var expired = meters.counter("booking.expiry.attempts","outcome","expired");
        double before = expired.count();
        long first=create(1,customer), second=create(2,customer), third=create(3,customer), paid=create(4,customer);
        timeout(first);
        var pending = timeout(paid);
        assertThat(deadline(first)).isEqualTo(clock.now.plusSeconds(600));
        clock.now = deadline(first).minusNanos(1);
        batch(0,0);
        post(callback(pending),success);
        clock.now = deadline(first);
        batch(2,0);
        released(first,"EXPIRED");
        released(second,"EXPIRED");
        assertThat(count("payments WHERE status='PENDING' AND paid_at IS NULL")).isOne();
        clock.now = clock.now.plusNanos(1);
        batch(1,0);
        released(third,"EXPIRED");
        batch(0,0);
        assertThat(expired.count()-before).isEqualTo(3);
        assertThat(count("bookings WHERE id=? AND status='CONFIRMED'",paid)).isOne();
        assertThat(count("field_slot_occupancies WHERE released_at IS NULL")).isOne();
        assertThat(count("refunds")).isZero();
    }

    @Test void callbackAtEqualityRollsBackWithRefundAndReplaysAfterRebooking() throws Exception {
        long id=create(1,customer);
        var original=timeout(id);
        String route=callback(original);
        check(call("POST",route,foreign,success),404);
        check(call("POST",route,owner,success),403);
        check(call("POST",observations(original)+"?attemptId="+UUID.randomUUID(),customer,success),409);
        clock.now=deadline(id);
        fault("demo_refund_jobs","INSERT");
        try {
            check(call("POST",route,customer,success),500);
            assertThat(count("mock_payment_callbacks")).isZero();
            assertThat(count("booking_status_history WHERE new_status='EXPIRED'")).isZero();
            assertThat(count("bookings WHERE status='PENDING_PAYMENT'")).isOne();
            assertThat(count("field_slot_occupancies WHERE released_at IS NULL")).isOne();
            assertThat(count("payments WHERE status='PENDING'")).isOne();
            assertThat(count("refunds")).isZero();
        } finally { restore("demo_refund_jobs"); }
        var result=post(route,success);
        assertThat(result.get("attemptId")).isEqualTo(original.get("attemptId"));
        assertThat(result.get("effectStatus").asText()).isEqualTo("APPLIED");
        long replacement=create(1,foreign);
        assertThat(post(route,success)).isEqualTo(result);
        check(call("POST",route,customer,cmd("FAILURE","success_001",null)),409);
        batch(0,0);
        released(id,"EXPIRED");
        full(id);
        held(replacement);
        assertThat(count("mock_payment_attempts")).isOne();
        assertThat(count("payment_provider_events")).isZero();
        assertThatThrownBy(() -> db.update("DELETE FROM mock_payment_callbacks")).hasMessageContaining("immutable");
        assertThat(check(call("POST","/api/demo/jobs/refund/run",admin,null),200).get("processed").asInt()).isOne();
    }

    void held(long id) {
        assertThat(count("""
                bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                WHERE b.id=? AND b.status='PENDING_PAYMENT' AND o.released_at IS NULL
                """,id)).isOne();
    }

    @Test void afterCancelOrExpiryDifferentCustomerHoldsSlotAndOnlyOneRefund() throws Exception {
        for (int i=1;i<=2;i++) {
            long id=create(i,customer);
            String route=callback(timeout(id));
            if (i==1) check(call("PATCH",cancel(id),customer,null),200);
            else {
                clock.now=deadline(id).plusSeconds(1);
                batch(1,0);
            }
            long replacement=create(i,foreign);
            post(route,cmd("TIMEOUT","unknown_01",null));
            post(route,cmd("FAILURE","failure_01",null));
            assertThat(count("payments WHERE booking_id=? AND status='PENDING'",id)).isOne();
            var paid=post(route,success);
            post(route,cmd("FAILURE","failure_02",null));
            post(route,cmd("TIMEOUT","unknown_02",null));
            assertThat(post(route,success)).isEqualTo(paid);
            assertThat(post(route,cmd("SUCCESS","same_charge",null)).get("effectStatus").asText())
                    .isEqualTo("ALREADY_APPLIED");
            held(replacement);
            released(id,i==1?"CANCELLED":"EXPIRED");
            full(id);
            // Cancel the replacement so it does not join the next batch.
            check(call("PATCH",cancel(replacement),foreign,null),200);
        }
    }

    @Test void replaySavedSuccessAtDeadlineWithoutNewAttempt() throws Exception {
        long id=create(1,customer);
        var failed=checkout(id,cmd("FAILURE","failed_01",null));
        String retry=cmd("SUCCESS","stored_01",failed.get("attemptId").asText());
        var first=post(observations(failed),retry);
        clock.now=deadline(id);
        var applied=post(observations(failed),retry);
        assertThat(applied.get("eventId")).isEqualTo(first.get("eventId"));
        assertThat(checkout(id,retry)).isEqualTo(applied);
        released(id,"EXPIRED");
        full(id);
    }

    @Test void callbackBeforeDeadlineThenCancelAndReplayStoredSuccess() throws Exception {
        long id=create(1,customer);
        var failed=checkout(id,cmd("FAILURE","failed_01",null));
        String retry=cmd("SUCCESS","stored_01",failed.get("attemptId").asText());
        var saved=post(observations(failed),retry);
        post(callback(saved),success);
        check(call("PATCH",cancel(id),customer,null),200);
        assertThat(checkout(id,retry).get("effectStatus").asText()).isEqualTo("APPLIED");
        assertThat(count("refunds WHERE amount=75000")).isOne();
        assertThat(count("mock_applied_charges")).isOne();
    }

    @Test void completedChargeRemainsReplayWithoutNewRefund() throws Exception {
        long id=create(1,customer);
        var paid=checkout(id,success);
        clock.now=db.queryForObject("SELECT end_at FROM bookings WHERE id=?",java.sql.Timestamp.class,id).toInstant();
        context.getBean(com.footballbooking.booking.application.BookingAutoCompletionJob.class).completeDueBookings();
        assertThat(count("bookings WHERE id=? AND status='COMPLETED'",id)).isOne();
        assertThat(checkout(id,success)).isEqualTo(paid);
        var same=post(callback(paid),cmd("SUCCESS","same_charge",null));
        assertThat(same.get("effectStatus").asText()).isEqualTo("ALREADY_APPLIED");
        assertThat(count("refunds")).isZero();
        assertThat(count("mock_applied_charges")).isOne();
        assertThat(count("field_slot_occupancies WHERE released_at IS NULL")).isZero();
    }

    @Test void failureAtEqualityExpiresWithoutAssumingPaymentFailure() throws Exception {
        long id=create(1,customer);
        var pending=timeout(id);
        clock.now=deadline(id);
        post(callback(pending),cmd("FAILURE","failed_01",null));
        released(id,"EXPIRED");
        assertThat(count("payments WHERE status='PENDING'")).isOne();
        assertThat(count("refunds")).isZero();
    }

    @Test void partialRemainsPartialAndOtherChargeIsReview() throws Exception {
        long id=create(1,customer);
        var failed=checkout(id,cmd("FAILURE","failed_01",null));
        String retry=cmd("SUCCESS","retry_001",failed.get("attemptId").asText());
        var paid=checkout(id,retry);
        check(call("PATCH",cancel(id),customer,null),200);
        clock.now=deadline(id).plusSeconds(1);
        assertThat(checkout(id,retry)).isEqualTo(paid);
        assertThat(post(callback(paid),success).get("effectStatus").asText()).isEqualTo("ALREADY_APPLIED");
        var review=post(callback(failed),cmd("SUCCESS","other_001",null));
        assertThat(review.get("effectStatus").asText()).isEqualTo("NEEDS_REVIEW");
        assertThat(post(callback(failed),cmd("SUCCESS","other_001",null))).isEqualTo(review);
        assertThat(count("mock_applied_charges")).isOne();
        assertThat(count("refunds")).isOne();
        assertThat(count("refunds WHERE amount=75000")).isOne();
        released(id,"CANCELLED");
    }

    @Test void tenBarrierRacesCallbackWorkerDuplicateAndCancellation() throws Exception {
        try (var pool=Executors.newFixedThreadPool(4)) {
            for (int i=1;i<=10;i++) {
                long id=create(i,customer);
                String route=callback(timeout(id));
                clock.now=deadline(id);
                var barrier=new CyclicBarrier(4);
                var worker=pool.submit(() -> {barrier.await(10,TimeUnit.SECONDS);return call("POST",JOB,admin,null);});
                var cancel=pool.submit(() -> {barrier.await(10,TimeUnit.SECONDS);return call("PATCH",cancel(id),customer,null);});
                var a=pool.submit(() -> {barrier.await(10,TimeUnit.SECONDS);return post(route,success);});
                var b=pool.submit(() -> {barrier.await(10,TimeUnit.SECONDS);return post(route,success);});
                assertThat(a.get(20,TimeUnit.SECONDS)).isEqualTo(b.get(20,TimeUnit.SECONDS));
                assertThat(check(worker.get(20,TimeUnit.SECONDS),200).get("failed").asInt()).isZero();
                int code=cancel.get(20,TimeUnit.SECONDS).statusCode();
                assertThat(code).isIn(200,409);
                released(id,code==200?"CANCELLED":"EXPIRED");
                full(id);
                assertThat(count("booking_status_history WHERE booking_id=? AND old_status='PENDING_PAYMENT'",id)).isOne();
                assertThat(count("mock_payment_callbacks WHERE booking_id=?",id)).isOne();
            }
        }
    }

    private void fault(String table, String operation) {
        db.execute("CREATE FUNCTION expiry_fault() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'expiry fault'; END $$");
        db.execute("CREATE TRIGGER expiry_fault AFTER "+operation+" ON "+table+" FOR EACH ROW EXECUTE FUNCTION expiry_fault()");
    }
    private void restore(String table) {
        db.execute("DROP TRIGGER expiry_fault ON "+table);
        db.execute("DROP FUNCTION expiry_fault()");
    }

    @Test void releaseFaultBackoffCapAndPerItemIsolation() throws Exception {
        long id=create(1,customer);
        clock.now=deadline(id);
        fault("field_slot_occupancies","UPDATE");
        try {
            for(int i=0;i<5;i++) {
                batch(0,1);
                held(id);
                assertThat(count("booking_status_history WHERE new_status='EXPIRED'")).isZero();
                assertThat(count("booking_expiry_retries WHERE failures=?",i+1)).isOne();
                clock.now=clock.now.plusSeconds(5L<<i).minusNanos(1);
                batch(0,0);
                clock.now=clock.now.plusNanos(1);
            }
        } finally { restore("field_slot_occupancies"); }
        long next=create(2,customer);
        clock.now=deadline(next);
        batch(1,0);
        released(next,"EXPIRED");
        held(id);
    }

    @Test void historyFaultPendingRetrySurvivesApplicationRestart() throws Exception {
        clock.now=clock.now.minusSeconds(700);
        long id=create(1,customer);
        clock.now=deadline(id);
        // Simulate loss of the transaction after release and flush, before the worker can commit.
        var tx=new org.springframework.transaction.support.TransactionTemplate(
                context.getBean(org.springframework.transaction.PlatformTransactionManager.class));
        tx.executeWithoutResult(status -> {
            assertThat(context.getBean(com.footballbooking.booking.application.DemoExpiry.class).expire(id,0)).isTrue();
            released(id,"EXPIRED");
            status.setRollbackOnly();
        });
        held(id);
        assertThat(count("booking_expiry_retries")).isZero();
        fault("booking_status_history","INSERT");
        try {
            batch(0,1);
            held(id);
            batch(0,0);
        } finally { restore("booking_status_history"); }
        try (var fresh=org.springframework.boot.SpringApplication.run(
                com.footballbooking.FootballBookingApiApplication.class,"--spring.profiles.active=demo",
                "--server.port=0","--server.address=127.0.0.1","--app.payment.mock.enabled=true",
                "--app.booking.expiry.delay-ms=3600000","--app.admin.email=demo4@example.com",
                "--app.auth.jwt-secret=restart-only-jwt-secret-with-at-least-32-bytes",
                "--spring.datasource.url="+PG.getJdbcUrl().split("\\?")[0],
                "--spring.datasource.username="+PG.getUsername(),"--spring.datasource.password="+PG.getPassword())) {
            port=fresh.getEnvironment().getRequiredProperty("local.server.port",Integer.class);
            admin=login(4);
            batch(1,0);
            batch(0,0);
            released(id,"EXPIRED");
        }
    }
}
