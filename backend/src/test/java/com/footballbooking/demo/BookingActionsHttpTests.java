package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.concurrent.*;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

class BookingActionsHttpTests extends DemoHttpFixture {
    @Test void invalidSelectionHasNoEffectAndOnlyServerSetsPriceTimeAndStatus() throws Exception {
        publishSlots();
        db.execute("INSERT INTO fields(id,stadium_id,name,field_type,status) VALUES(2,1,'Closed','FIVE_A_SIDE','INACTIVE')");
        var body = """
                {"fieldId":1,"slotTemplateId":1,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567",
                 "startTime":"18:00","endTime":"20:00","totalPrice":1,"status":"CONFIRMED"}
                """.formatted(date());
        reject(body.replace(date(), "2001-01-01"), 400, "INVALID_BOOKING_DATE");
        reject(body.replace("\"fieldId\":1", "\"fieldId\":2"), 409, "FIELD_NOT_AVAILABLE");
        reject(body.replace("\"slotTemplateId\":1", "\"slotTemplateId\":999"), 404, "SLOT_NOT_FOUND");
        reject(body.replace("\"fieldId\":1", "\"fieldId\":999"), 404, "RESOURCE_NOT_FOUND");
        var response = call("POST", "/api/bookings", customer, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        var saved = json.readTree(response.body());
        assertThat(saved.get("totalPrice").decimalValue()).isEqualByComparingTo("150000");
        assertThat(saved.get("status").asText()).isEqualTo("PENDING_PAYMENT");
        assertThat(saved.get("startTime").asText()).startsWith("06:00");
        assertThat(saved.get("endTime").asText()).startsWith("07:00");
    }

    private void reject(String body, int status, String code) throws Exception {
        var response = call("POST", "/api/bookings", customer, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        assertThat(json.readTree(response.body()).get("code").asText()).isEqualTo(code);
        assertThat(db.queryForObject("SELECT count(*) FROM bookings", Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT count(*) FROM field_slot_occupancies", Integer.class)).isZero();
    }

    @Test void tenSameSlotRacesAcrossCustomers() throws Exception {
        publishSlots();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int slot = 1; slot <= 10; slot++) {
                var body = """
                        {"fieldId":1,"slotTemplateId":%d,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"}
                        """.formatted(slot, date());
                var barrier = new CyclicBarrier(2);
                var a = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return call("POST", "/api/bookings", customer, body);
                });
                var b = pool.submit(() -> {
                    barrier.await(10, TimeUnit.SECONDS);
                    return call("POST", "/api/bookings", foreign, body);
                });
                var first = a.get(20, TimeUnit.SECONDS);
                var second = b.get(20, TimeUnit.SECONDS);
                assertThat(java.util.List.of(first.statusCode(), second.statusCode())).containsExactlyInAnyOrder(201, 409);
                var winner = first.statusCode() == 201 ? first : second;
                long id = json.readTree(winner.body()).get("id").asLong();
                assertThat(db.queryForObject("""
                        SELECT count(*) FROM bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                        JOIN booking_status_history h ON h.booking_id=b.id AND h.new_status=b.status
                        WHERE b.id=? AND b.customer_id=? AND b.status='PENDING_PAYMENT' AND o.released_at IS NULL
                        """, Integer.class, id, first == winner ? 2 : 3)).isOne();
                assertThat(db.queryForObject("SELECT count(*) FROM bookings", Integer.class)).isEqualTo(slot);
                assertThat(db.queryForObject("SELECT count(*) FROM field_slot_occupancies", Integer.class)).isEqualTo(slot);
            }
        }
    }

    private JsonNode create(boolean offline) throws Exception {
        publishSlots();
        var result = call("POST", offline ? "/api/owner/bookings" : "/api/bookings", offline ? owner : customer,
                """
                {"fieldId":1,"slotTemplateId":1,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"%s}
                """.formatted(date(), offline ? ",\"customerId\":2" : ""));
        assertThat(result.statusCode()).as(result.body()).isEqualTo(201);
        return json.readTree(result.body());
    }

    private void checkActions(JsonNode booking, boolean asOwner, String... expected) throws Exception {
        String url = (asOwner ? "/api/owner/bookings/" : "/api/bookings/") + booking.get("id");
        var result = call("GET", url, asOwner ? owner : customer, null);
        assertThat(result.statusCode()).isEqualTo(200);
        var detail = json.readTree(result.body());
        assertThat(Instant.parse(detail.get("serverTime").asText())).isEqualTo(clock.now);
        if (!asOwner) assertThat(detail.path("ownerActions").isNull() || !detail.has("ownerActions")).isTrue();
        assertThat(detail.path("allowedActions").isArray()).isTrue();
        var actions = new ArrayList<String>();
        detail.get("allowedActions").forEach(action -> actions.add(action.asText()));
        assertThat(actions).containsExactlyInAnyOrder(expected);
    }

    @Test void onlineExpiryRestrictsCheckoutWithoutChangingBooking() throws Exception {
        clock.now = clock.now.truncatedTo(java.time.temporal.ChronoUnit.MICROS).plusNanos(900);
        var booking = create(false);
        checkActions(booking, false, "MOCK_CHECKOUT", "CANCEL");
        checkActions(booking, true);
        var expires = Instant.parse(booking.get("expiresAt").asText());
        assertThat(expires).isEqualTo(db.queryForObject("SELECT expires_at FROM bookings", java.sql.Timestamp.class).toInstant());
        clock.now = expires.minusNanos(1);
        checkActions(booking, false, "MOCK_CHECKOUT", "CANCEL");
        clock.now = expires;
        checkActions(booking, false, "CANCEL");
        assertThat(db.queryForObject("SELECT status FROM bookings", String.class)).isEqualTo("PENDING_PAYMENT");
        assertThat(call("GET", "/api/bookings/" + booking.get("id"), foreign, null).statusCode()).isEqualTo(404);
        var docs = call("GET", "/v3/api-docs", admin, null);
        assertThat(docs.body()).contains("allowedActions", "serverTime", "paymentSummary", "MOCK_CHECKOUT");
    }

    @Test void offlineBoundariesAreDifferentForCashAndCancellation() throws Exception {
        var booking = create(true);
        checkActions(booking, true, "CANCEL", "MARK_PAID");
        checkActions(booking, false, "CANCEL");
        clock.now = Instant.parse(booking.get("startAt").asText());
        checkActions(booking, true, "MARK_PAID");
        checkActions(booking, false);
        clock.now = Instant.parse(booking.get("endAt").asText());
        checkActions(booking, true, "COMPLETE");
        checkActions(booking, false);
    }
}
