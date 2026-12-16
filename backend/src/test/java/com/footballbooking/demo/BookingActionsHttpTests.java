package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

class BookingActionsHttpTests extends DemoHttpFixture {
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
