package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.*;

class CancellationHttpTests extends DemoHttpFixture {
    private static final String REASON = "{\"reason\":\"Pitch repair\"}";
    private static final String PREVIEW = "/cancellation-preview";
    private final String success = cmd("SUCCESS", "checkout_1", null);

    @BeforeEach void setup() { publishSlots(); }

    private JsonNode check(HttpResponse<String> response, int status) throws Exception {
        assertThat(response.statusCode()).as(response.uri()+" "+response.body()).isEqualTo(status);
        return json.readTree(response.body());
    }

    private long create(int slot, String token) throws Exception {
        boolean offline = token.equals(owner);
        return check(call("POST",offline ? "/api/owner/bookings" : "/api/bookings", token, """
            {"fieldId":1,"slotTemplateId":%d,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"%s}
            """.formatted(slot,date(),offline ? ",\"customerId\":2" : "")),201).get("id").asLong();
    }

    private String mine(long id) { return "/api/bookings/"+id; }
    private String stadium(long id) { return "/api/owner/bookings/"+id; }
    private String checkout(long id) { return "/api/demo/bookings/"+id+"/checkout"; }
    private String cashPaid(long id) {
        return "/api/owner/payments/"+db.queryForObject("SELECT id FROM payments WHERE booking_id=?",Long.class,id)+"/paid";
    }
    private Instant start(long id) {
        return db.queryForObject("SELECT start_at FROM bookings WHERE id=?",java.sql.Timestamp.class,id).toInstant();
    }
    private int count(String table, Object... params) {
        return db.queryForObject("SELECT count(*) FROM "+table,Integer.class,params);
    }
    private void released(long id) {
        assertThat(count("booking_status_history WHERE booking_id=? AND new_status='CANCELLED'",id)).isOne();
        assertThat(count("""
                bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                WHERE b.id=? AND b.status='CANCELLED' AND b.cancelled_at=o.released_at
                AND o.release_correlation_id IS NOT NULL
                """,id)).isOne();
    }
    private void held(long id, String status) {
        assertThat(count("booking_status_history WHERE booking_id=? AND new_status='CANCELLED'",id)).isZero();
        assertThat(count("""
                bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                WHERE b.id=? AND b.status=? AND b.cancelled_at IS NULL AND o.released_at IS NULL
                """,id,status)).isOne();
    }
    private long paid(int slot) throws Exception {
        long id = create(slot,customer);
        check(call("POST",checkout(id),customer,success),200);
        return id;
    }
    private JsonNode preview(long id, boolean byOwner, long amount) throws Exception {
        var result = check(call("GET",(byOwner ? stadium(id) : mine(id))+PREVIEW,byOwner ? owner : customer,null),200);
        assertThat(result.get("entitlement").asLong()).isEqualTo(amount);
        assertThat(result.get("newRefund").asLong()).isEqualTo(amount);
        return result;
    }
    private void cancel(long id, boolean byOwner, int expected) throws Exception {
        check(call("PATCH",(byOwner ? stadium(id) : mine(id))+"/cancel",byOwner ? owner : customer,
                byOwner ? REASON : null), expected);
    }

    @Test void pendingTimeoutPreservesEvidenceAndReleasesOnceEvenAfterRebooking() throws Exception {
        clock.now = clock.now.truncatedTo(java.time.temporal.ChronoUnit.MICROS).plusNanos(900);
        long id = create(1,customer);
        check(call("POST",checkout(id),customer,cmd("TIMEOUT","timeout_1",null)),200);
        clock.now = clock.now.minusSeconds(1);
        cancel(id,false,409);
        held(id,"PENDING_PAYMENT");
        clock.now = clock.now.plusSeconds(1);
        preview(id,false,0);
        cancel(id,true,409);
        cancel(id,false,200);
        long replacement = create(1,foreign);
        cancel(id,false,200);
        released(id);
        held(replacement,"PENDING_PAYMENT");
        assertThat(count("payments WHERE status='PENDING'")).isOne();
        assertThat(count("refunds")).isZero();
        assertThat(check(call("GET","/api/demo/payments/"+db.queryForObject("SELECT id FROM payments",Long.class)
                +"/observations",customer,null),200).toString()).contains("TIMEOUT");
    }

    @Test void snapshotCutoffHalfUpZeroFullAndStalePreview() throws Exception {
        db.update("UPDATE field_slot_templates SET price_amount=150001 WHERE id=1");
        long partial = paid(1);
        long zero = paid(2);
        check(call("PUT","/api/owner/stadiums/1/cancellation-policy",owner,
                "{\"tiers\":[{\"cutoffMinutes\":0,\"refundPercentage\":100}]}"),200);
        long full = paid(3);
        preview(full,false,150000);
        cancel(full,false,200);
        clock.now = start(partial).minusSeconds(3600);
        var quote = preview(partial,false,75001);
        assertThat(quote.get("cutoffMinutes").asLong()).isEqualTo(60);
        check(call("PATCH",mine(partial)+"/cancel",customer,null,quote.get("token").asText()),200);
        check(call("POST",checkout(partial),customer,success),200);
        clock.now = start(zero).minusSeconds(3600);
        var token = preview(zero,false,75000).get("token").asText();
        clock.now = clock.now.plusNanos(1);
        assertThat(check(call("PATCH",mine(zero)+"/cancel",customer,null,token),409).toString())
                .contains("CANCEL_PREVIEW_CHANGED");
        held(zero,"CONFIRMED");
        preview(zero,false,0);
        cancel(zero,false,200);
        for (long id : List.of(partial,zero,full)) released(id);
        assertThat(count("refunds")).isEqualTo(2);
        assertThat(count("refunds WHERE amount=75001")).isOne();
        assertThat(count("refunds WHERE amount=150000")).isOne();
        assertThat(count("demo_refund_jobs")).isEqualTo(2);
    }

    @Test void startIsExclusiveForBothRolesAndPending() throws Exception {
        long confirmed = paid(1);
        long pending = create(2,customer);
        for (long id : List.of(confirmed,pending)) {
            clock.now = start(id);
            for (int i=0;i<2;i++) {
                check(call("GET",mine(id)+PREVIEW,customer,null),409);
                cancel(id,false,409);
                cancel(id,true,409);
                clock.now = clock.now.plusSeconds(1);
            }
            held(id,id==pending ? "PENDING_PAYMENT" : "CONFIRMED");
        }
        assertThat(count("refunds")).isZero();
    }

    @Test void accessReasonOwnerFullAndAudit() throws Exception {
        long id = paid(1);
        check(call("GET",mine(id)+PREVIEW,foreign,null),404);
        check(call("PATCH",mine(id)+"/cancel",foreign,null),404);
        check(call("PATCH",mine(id)+"/cancel",null,null),401);
        check(call("PATCH",mine(id)+"/cancel",owner,null),403);
        check(call("PATCH",mine(id)+"/cancel",customer,"{\"amount\":1}"),400);
        check(call("PATCH",stadium(id)+"/cancel",customer,REASON),403);
        check(call("PATCH",stadium(id)+"/cancel",admin,REASON),403);
        db.update("UPDATE users SET role='OWNER' WHERE id=3");
        String other = login(3);
        check(call("GET",stadium(id)+PREVIEW,other,null),404);
        check(call("PATCH",stadium(id)+"/cancel",other,REASON),404);
        for (String bad : List.of("{}", "{\"reason\":\" \"}", REASON.replace("}",",\"amount\":1}")))
            check(call("PATCH",stadium(id)+"/cancel",owner,bad),400);
        held(id,"CONFIRMED");
        clock.now = start(id).minusSeconds(1);
        preview(id,false,0);
        preview(id,true,150000);
        cancel(id,true,200);
        cancel(id,true,200);
        cancel(id,false,409);
        check(call("PATCH",stadium(id)+"/cancel",owner,REASON.replace("repair","closed")),409);
        released(id);
        assertThat(count("""
            booking_status_history h JOIN demo_refund_intents i ON i.correlation=h.correlation_id
            WHERE h.transition_source='OWNER_CANCEL' AND h.changed_by=1 AND h.actor_type='OWNER'
            AND h.reason='Pitch repair' AND i.amount=150000 AND i.method='MOCK'
            """)).isOne();
        assertThat(check(call("GET","/v3/api-docs",admin,null),200).toString())
                .contains("/api/owner/bookings/{id}/cancel","/api/bookings/{id}/cancellation-preview","CANCEL_STARTED");
    }

    @Test void cashUnpaidAndPaidUseDifferentBoundaries() throws Exception {
        long unpaid = create(1,owner);
        preview(unpaid,true,0);
        cancel(unpaid,true,200);
        check(call("PATCH",cashPaid(unpaid),owner,null),409);
        released(unpaid);
        assertThat(count("refunds")).isZero();
        for (boolean byOwner : List.of(true,false)) {
            long id = create(1,owner);
            check(call("PATCH",cashPaid(id),owner,null),200);
            long expected = byOwner ? 150000 : 75000;
            preview(id,byOwner,expected);
            cancel(id,byOwner,200);
            released(id);
            long refund = db.queryForObject("""
                SELECT id FROM refunds WHERE status='REFUND_PENDING' AND method='CASH' AND amount=?
                """,Long.class,expected);
            check(call("POST","/api/owner/refunds/"+refund+"/acknowledge-cash",owner,
                    "{\"commandKey\":\"cash_key_1\",\"reference\":\"receipt-1\"}"),200);
        }
        assertThat(count("refunds WHERE status='REFUNDED'")).isEqualTo(2);
        assertThat(count("demo_refund_jobs")).isZero();
    }

    @Test void rollbackAtEveryWriteThenRetry() throws Exception {
        long id = paid(1);
        db.execute("""
            CREATE OR REPLACE FUNCTION fail_cancel() RETURNS trigger LANGUAGE plpgsql AS $$
            BEGIN RAISE EXCEPTION 'injected cancellation failure'; END $$;
            """);
        for (String table : List.of("demo_refund_intents","demo_refund_jobs","booking_status_history","field_slot_occupancies")) {
            String op = table.equals("field_slot_occupancies") ? "UPDATE" : "INSERT";
            db.execute("CREATE TRIGGER fail_cancel AFTER "+op+" ON "+table+" FOR EACH ROW EXECUTE FUNCTION fail_cancel()");
            try {
                assertThat(call("PATCH",mine(id)+"/cancel",customer,null).statusCode()).isEqualTo(500);
            } finally {
                db.execute("DROP TRIGGER fail_cancel ON "+table);
            }
            held(id,"CONFIRMED");
            for (String name : List.of("refunds","demo_refund_intents","demo_refund_jobs")) assertThat(count(name)).isZero();
        }
        cancel(id,false,200);
        released(id);
        assertThat(count("demo_refund_jobs")).isOne();
    }

    @Test void tenCheckoutRacesWithDuplicateCancelAndRebook() throws Exception {
        try (var pool = Executors.newFixedThreadPool(3)) {
            for (int slot=1;slot<=10;slot++) {
                long id = create(slot,customer);
                var barrier = new CyclicBarrier(3);
                Callable<Integer> cancel = () -> {
                    barrier.await(10,TimeUnit.SECONDS);
                    return call("PATCH",mine(id)+"/cancel",customer,null).statusCode();
                };
                var first = pool.submit(cancel);
                var second = pool.submit(cancel);
                var pay = pool.submit(() -> {
                    barrier.await(10,TimeUnit.SECONDS);
                    return call("POST",checkout(id),customer,success).statusCode();
                });
                assertThat(first.get(20,TimeUnit.SECONDS)).isEqualTo(200);
                assertThat(second.get(20,TimeUnit.SECONDS)).isEqualTo(200);
                int result = pay.get(20,TimeUnit.SECONDS);
                assertThat(result).isIn(200,409);
                released(id);
                int paid = result == 200 ? 1 : 0;
                assertThat(count("payments WHERE booking_id=? AND status='PAID'",id)).isEqualTo(paid);
                assertThat(count("demo_refund_intents WHERE booking_id=? AND amount=75000",id)).isEqualTo(paid);
                long replacement = create(slot,foreign);
                check(call("POST",checkout(id),customer,success),result);
                held(replacement,"PENDING_PAYMENT");
                released(id);
            }
        }
        assertThat(count("refunds")).isEqualTo(count("payments WHERE status='PAID'"));
    }
}
