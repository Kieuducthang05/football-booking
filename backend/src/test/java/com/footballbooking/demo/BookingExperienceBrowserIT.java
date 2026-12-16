package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class BookingExperienceBrowserIT extends DemoHttpFixture {
    @Test void sameSlotAndBookingThroughRefund() throws Exception {
        publishSlots();
        var log = new File("target/bd08-browser.log");
        var process = new ProcessBuilder("node", "booking-experience.mjs", Integer.toString(port), date())
                .directory(new File("../frontend")).redirectErrorStream(true).redirectOutput(log).start();
        try {
            assertThat(process.waitFor(90, TimeUnit.SECONDS)).isTrue();
            System.out.println(Files.readString(log.toPath()));
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        assertThat(db.queryForObject("SELECT count(*) FROM bookings", Integer.class)).isOne();
        assertThat(db.queryForObject("""
                SELECT count(*) FROM bookings b JOIN payments p ON p.booking_id=b.id
                JOIN refunds r ON r.payment_id=p.id JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                WHERE b.status='CANCELLED' AND p.status='PAID' AND p.method='MOCK' AND p.amount=150000
                  AND r.status='REFUNDED' AND r.amount=75000 AND o.released_at IS NOT NULL
                """, Integer.class)).isOne();
    }
}
