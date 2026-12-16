package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class OfflineBrowserIT extends DemoHttpFixture {
    @Test void ownerCreatesCollectsAndCompletesInChromium() throws Exception {
        publishSlots();
        File log = new File("target/bd07-browser.log");
        var process = new ProcessBuilder("node","offline-demo.mjs",Integer.toString(port),date())
                .directory(new File("../frontend")).redirectErrorStream(true).redirectOutput(log).start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(75);
            while (process.isAlive() && System.nanoTime()<deadline) {
                if (Files.readString(log.toPath()).contains("ready for endAt")) {
                    clock.now = db.queryForObject("SELECT end_at FROM bookings",java.sql.Timestamp.class).toInstant();
                    process.getOutputStream().write(1);
                    process.getOutputStream().flush();
                    break;
                }
                Thread.sleep(100);
            }
            assertThat(process.waitFor(45,TimeUnit.SECONDS)).isTrue();
            System.out.println(Files.readString(log.toPath()));
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        assertThat(db.queryForObject("""
                SELECT count(*) FROM bookings b JOIN payments p ON p.booking_id=b.id
                JOIN cash_collections c ON c.payment_id=p.id
                JOIN field_slot_occupancies o ON o.id=b.occupancy_id
                JOIN booking_status_history h ON h.booking_id=b.id AND h.transition_source='OWNER_OFFLINE_COMPLETION'
                WHERE b.completed_at=b.end_at AND o.released_at=b.completed_at AND c.amount=150000
                AND c.reference='DEMO-01' AND p.status='PAID' AND b.status='COMPLETED'
                """,Integer.class)).isOne();
    }
}
