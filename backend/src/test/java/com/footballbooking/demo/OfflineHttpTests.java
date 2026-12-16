package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.*;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.footballbooking.booking.application.BookingAutoCompletionJob;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OfflineHttpTests extends DemoHttpFixture {
    static final String ROOT = "/api/owner/bookings";
    static final String BODY = """
            {"commandKey":"cash_001","reference":"A01","reason":"Pitch fee"}
            """;
    static final String CANCEL = "{\"reason\":\"Pitch repair\"}";
    String other;

    @BeforeEach void setup() throws Exception {
        publishSlots();
        db.update("""
                INSERT INTO users(id,email,password_hash,full_name,role,status)
                VALUES(5,'demo5@example.com',?,'Other','OWNER','ACTIVE')
                """, encoder.encode("Demo-password-123!"));
        other = login(5);
        clock.now = clock.now.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    JsonNode check(HttpResponse<String> r, int expected) throws Exception {
        assertThat(r.statusCode()).as(r.uri()+" "+r.body()).isEqualTo(expected);
        return json.readTree(r.body());
    }

    String request(int slot, String extra) {
        return """
                {"fieldId":1,"slotTemplateId":%d,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"%s}
                """.formatted(slot,date(),extra);
    }

    long create(int slot) throws Exception {
        var r = check(call("POST",ROOT,owner,request(slot,",\"customerId\":2")),201);
        assertThat(r.path("source").asText()).isEqualTo("OFFLINE_BOOKING");
        assertThat(r.path("status").asText()).isEqualTo("CONFIRMED");
        return r.get("id").asLong();
    }

    String path(long id) { return ROOT+"/"+id; }
    HttpResponse<String> collect(long id) throws Exception {
        return call("PATCH",path(id)+"/mark-paid",owner,BODY);
    }
    HttpResponse<String> complete(long id) throws Exception {
        return call("PATCH",path(id)+"/complete",owner,null);
    }
    JsonNode actions(long id) throws Exception {
        return check(call("GET",path(id),owner,null),200).get("ownerActions");
    }
    int count(String table, Object... args) {
        return db.queryForObject("SELECT count(*) FROM "+table,Integer.class,args);
    }
    String money(long id) {
        return db.queryForObject("""
                SELECT to_jsonb(p)::text || coalesce(to_jsonb(c)::text,'')
                FROM payments p LEFT JOIN cash_collections c ON c.payment_id=p.id WHERE p.booking_id=?
                """,String.class,id);
    }
    Instant end(long id) {
        return db.queryForObject("SELECT end_at FROM bookings WHERE id=?",java.sql.Timestamp.class,id).toInstant();
    }

    @Test void roleObjectSourceAndServerAmount() throws Exception {
        String body = request(1,",\"customerId\":2");
        check(call("POST",ROOT,other,body),404);
        check(call("POST",ROOT,customer,body),403);
        check(call("POST","/api/bookings",customer,request(1,",\"paymentMethod\":\"CASH\"")),400);
        long id = create(1);
        String route = path(id)+"/mark-paid";
        assertThat(money(id)).contains("UNPAID","CASH");
        assertThat(actions(id).get("markPaid").asBoolean()).isTrue();
        check(call("PATCH",route,null,BODY),401);
        check(call("PATCH",route,customer,BODY),403);
        check(call("PATCH",route,admin,BODY),403);
        check(call("PATCH",route,other,BODY),404);
        check(call("PATCH",route,owner,BODY.replace("A01"," ")),400);
        check(call("PATCH",route,owner,BODY.replace("}",",\"amount\":1}")),400);
        var denied = check(call("POST","/api/payments",customer,
                "{\"bookingId\":"+id+",\"method\":\"CASH\"}"),403);
        assertThat(denied.get("code").asText()).isEqualTo("CASH_PAYMENT_OWNER_ONLY");
        long online = check(call("POST","/api/bookings",customer,request(2,"")),201).get("id").asLong();
        check(call("POST","/api/demo/bookings/"+online+"/checkout",customer,cmd("SUCCESS","checkout_1",null)),200);
        check(collect(online),409);
        assertThat(actions(online).get("markPaid").asBoolean()).isFalse();
        assertThat(actions(online).get("complete").asBoolean()).isFalse();
        assertThat(count("cash_collections")).isZero();
        var docs = check(call("GET","/v3/api-docs",admin,null),200);
        assertThat(docs.toString()).contains("/api/owner/bookings/{id}/mark-paid","ownerActions","CASH_COLLECTION_CONFLICT");
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/offline-api.json"),docs.toString());
    }

    @Test void receiptRollbackReplayAndSeparateCashRefund() throws Exception {
        long id = create(1);
        String before = money(id);
        db.execute("""
                CREATE OR REPLACE FUNCTION fail_collection() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'injected collection failure'; END $$;
                CREATE TRIGGER fail_collection AFTER INSERT ON cash_collections
                FOR EACH ROW EXECUTE FUNCTION fail_collection()
                """);
        try { check(collect(id),500); }
        finally { db.execute("DROP TRIGGER fail_collection ON cash_collections"); }
        assertThat(money(id)).isEqualTo(before);
        assertThat(count("notifications WHERE type='PAYMENT_PAID'")).isZero();
        var r = check(collect(id),200);
        assertThat(r.get("amount").asLong()).isEqualTo(150000);
        assertThat(r.get("status").asText()).isEqualTo("PAID");
        assertThat(count("""
                cash_collections c JOIN payments p ON p.id=c.payment_id JOIN bookings b ON b.id=c.booking_id
                WHERE c.actor_id=1 AND c.command_key='cash_001' AND c.reference='A01' AND c.reason='Pitch fee'
                AND c.amount=p.amount AND c.paid_at=p.paid_at AND p.provider IS NULL
                AND p.provider_transaction_id IS NULL AND b.status='CONFIRMED'
                """)).isOne();
        assertThatThrownBy(() -> db.update("DELETE FROM cash_collections")).hasMessageContaining("immutable");
        assertThat(check(collect(id),200).get("paidAt")).isEqualTo(r.get("paidAt"));
        check(call("PATCH",path(id)+"/mark-paid",owner,BODY.replace("A01","B02")),409);
        check(call("PATCH",path(id)+"/mark-paid",owner,BODY.replace("001","002")),409);
        check(call("PATCH",path(id)+"/mark-paid",other,BODY),404);
        check(call("PATCH",path(id)+"/cancel",owner,CANCEL),200);
        check(collect(id),200);
        assertThat(count("refunds WHERE amount=150000 AND status='REFUND_PENDING' AND method='CASH'")).isOne();
        long refund = db.queryForObject("SELECT id FROM refunds",Long.class);
        check(call("POST","/api/owner/refunds/"+refund+"/acknowledge-cash",owner,
                "{\"commandKey\":\"cash_ack_1\",\"reference\":\"refund-1\"}"),200);
        check(collect(id),200);
        assertThat(count("refunds WHERE status='REFUNDED'")).isOne();
        assertThat(count("notifications WHERE type='PAYMENT_PAID'")).isEqualTo(2);
        assertThat(count("cash_collections")).isOne();
    }

    @Test void tenConcurrentDuplicateCollectionsVersusCancellation() throws Exception {
        try (var pool = Executors.newFixedThreadPool(3)) {
            for (int i=1; i<=10; i++) {
                long id = create(i);
                var barrier = new CyclicBarrier(3);
                Callable<Integer> command = () -> { barrier.await(10,TimeUnit.SECONDS); return collect(id).statusCode(); };
                var first = pool.submit(command);
                var second = pool.submit(command);
                var cancel = pool.submit(() -> {
                    barrier.await(10,TimeUnit.SECONDS);
                    return call("PATCH",path(id)+"/cancel",owner,CANCEL);
                });
                check(cancel.get(20,TimeUnit.SECONDS),200);
                int status = first.get(20,TimeUnit.SECONDS);
                assertThat(status).isIn(200,409);
                assertThat(second.get(20,TimeUnit.SECONDS)).isEqualTo(status);
                int n = status == 200 ? 1 : 0;
                assertThat(count("cash_collections WHERE booking_id=?",id)).isEqualTo(n);
                assertThat(count("payments WHERE booking_id=? AND status='PAID'",id)).isEqualTo(n);
                assertThat(count("refunds r JOIN payments p ON p.id=r.payment_id WHERE p.booking_id=? AND r.amount=150000",id)).isEqualTo(n);
                assertThat(count("bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id WHERE b.id=? AND b.cancelled_at=o.released_at",id)).isOne();
            }
        }
    }

    @Test void collectionDuringPlayAndLegacyRouteShareTheDeadline() throws Exception {
        long id = create(1), second = create(2);
        clock.now = end(id).minusNanos(1);
        assertThat(actions(id).get("cancel").asBoolean()).isFalse();
        assertThat(actions(id).get("markPaid").asBoolean()).isTrue();
        var first = check(collect(id),200);
        assertThat(Instant.parse(first.get("paidAt").asText())).isBefore(end(id));
        assertThat(check(collect(id),200).get("paidAt")).isEqualTo(first.get("paidAt"));
        clock.now = end(second);
        long payment = db.queryForObject("SELECT id FROM payments WHERE booking_id=?",Long.class,second);
        check(call("PATCH","/api/owner/payments/"+payment+"/paid",owner,null),409);
        check(collect(second),409);
        assertThat(count("cash_collections")).isOne();
    }

    @Test void endBoundaryAndManualWorkerRacePreserveEvidence() throws Exception {
        long paid = create(1), unpaid = create(2), after = create(3);
        check(collect(paid),200);
        String receipt = money(paid), before = money(unpaid);
        var job = context.getBean(BookingAutoCompletionJob.class);
        assertThat(end(paid).minusSeconds(3600).atZone(ZoneOffset.UTC).toLocalDate().toString()).isNotEqualTo(date());
        clock.now = end(paid).minusNanos(1);
        assertThat(actions(paid).get("complete").asBoolean()).isFalse();
        check(complete(paid),409);
        job.completeDueBookings();
        assertThat(count("bookings WHERE status='COMPLETED'")).isZero();
        clock.now = end(paid);
        assertThat(actions(paid).get("complete").asBoolean()).isTrue();
        assertThat(actions(paid).get("cancel").asBoolean()).isFalse();
        check(call("PATCH",path(paid)+"/complete",other,null),404);
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var manual = pool.submit(() -> { barrier.await(10,TimeUnit.SECONDS); return complete(paid); });
            barrier.await(10,TimeUnit.SECONDS);
            job.completeDueBookings();
            check(manual.get(20,TimeUnit.SECONDS),200);
        }
        check(complete(paid),200);
        check(collect(paid),200);
        clock.now = end(unpaid);
        assertThat(actions(unpaid).get("markPaid").asBoolean()).isFalse();
        check(collect(unpaid),409);
        job.completeDueBookings();
        clock.now = end(after).plusSeconds(37);
        check(complete(after),200);
        job.completeDueBookings();
        assertThat(money(paid)).isEqualTo(receipt);
        assertThat(money(unpaid)).isEqualTo(before);
        assertThat(count("cash_collections")).isOne();
        assertThat(count("refunds")).isZero();
        assertThat(count("payments WHERE status='UNPAID'")).isEqualTo(2);
        for (long id : new long[]{paid,unpaid,after}) {
            assertThat(count("""
                    bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                    JOIN booking_status_history h ON h.booking_id=b.id AND h.new_status='COMPLETED'
                    WHERE b.id=? AND b.status='COMPLETED' AND b.completed_at=o.released_at
                    AND b.completed_at=h.created_at AND b.completed_at=? AND o.release_correlation_id IS NOT NULL
                    """,id,java.sql.Timestamp.from(end(id).plusSeconds(id==after?37:0)))).isOne();
            assertThat(count("notifications WHERE type='BOOKING_COMPLETED' AND reference_id=?",id)).isOne();
        }
    }
}
