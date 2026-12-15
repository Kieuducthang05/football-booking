package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;

abstract class ExpiryFixture extends DemoHttpFixture {
    static final String JOB = "/api/demo/jobs/expiry/run";
    final String success = cmd("SUCCESS","success_001",null);

    @BeforeEach void slots() {
        publishSlots();
        clock.now = clock.now.truncatedTo(java.time.temporal.ChronoUnit.MICROS);
    }

    JsonNode check(HttpResponse<String> response, int expected) throws Exception {
        assertThat(response.statusCode()).as(response.uri()+" "+response.body()).isEqualTo(expected);
        return json.readTree(response.body());
    }

    long create(int slot, String token) throws Exception {
        return check(call("POST","/api/bookings",token,"""
            {"fieldId":1,"slotTemplateId":%d,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"}
            """.formatted(slot,date())),201).get("id").asLong();
    }

    Instant deadline(long id) {
        return db.queryForObject("SELECT expires_at FROM bookings WHERE id=?",java.sql.Timestamp.class,id).toInstant();
    }

    JsonNode post(String route, String body) throws Exception {
        return check(call("POST",route,customer,body),200);
    }

    JsonNode checkout(long id, String body) throws Exception {
        return post("/api/demo/bookings/"+id+"/checkout",body);
    }

    JsonNode timeout(long id) throws Exception {
        return checkout(id,cmd("TIMEOUT","timeout_001",null));
    }

    String observations(JsonNode e) { return "/api/demo/payments/"+e.get("paymentId")+"/observations"; }
    String callback(JsonNode e) { return observations(e)+"?attemptId="+e.get("attemptId").asText(); }
    String cancel(long id) { return "/api/bookings/"+id+"/cancel"; }

    void batch(int expired, int failed) throws Exception {
        var result = check(call("POST",JOB,admin,null),200);
        assertThat(result.get("expired").asInt()).isEqualTo(expired);
        assertThat(result.get("failed").asInt()).isEqualTo(failed);
    }

    int count(String table, Object... params) {
        return db.queryForObject("SELECT count(*) FROM "+table,Integer.class,params);
    }

    void released(long id, String status) {
        assertThat(count("""
                bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                JOIN booking_status_history h ON h.booking_id=b.id AND h.new_status=b.status
                WHERE b.id=? AND b.status=? AND o.released_at=h.created_at AND o.release_correlation_id IS NOT NULL
                AND (b.status='CANCELLED' OR (h.actor_type='SYSTEM' AND h.transition_source='PAYMENT_EXPIRATION'
                    AND h.correlation_id='EXPIRY-'||b.id AND h.created_at>=b.expires_at))
                """,id,status)).isOne();
    }

    void full(long id) {
        assertThat(count("""
            demo_refund_intents i JOIN refunds r ON r.id=i.refund_id
            JOIN payments p ON p.id=i.payment_id JOIN mock_applied_charges c ON c.payment_id=p.id
            WHERE i.booking_id=? AND i.target=150000 AND p.status='PAID' AND p.method='MOCK'
            AND p.provider_transaction_id='MOCK-'||c.attempt_id AND r.amount=p.amount
            AND r.status='REFUND_PENDING' AND i.correlation='LATE-'||c.event_id
            """,id)).isOne();
        assertThat(count("refunds r JOIN payments p ON p.id=r.payment_id WHERE p.booking_id=?",id)).isOne();
    }
}
