package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;
import java.io.File;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/** Run explicitly with -Dtest=MockCheckoutBrowserIT after building frontend/dist. */
class MockCheckoutBrowserIT extends DemoHttpFixture {
    @Test void customerCheckoutFromBrowser() throws Exception {
        publishSlots();
        var process = new ProcessBuilder("node", "checkout-demo.mjs", Integer.toString(port), date())
                .directory(new File("../frontend")).redirectErrorStream(true)
                .redirectOutput(new File("target/bd03-browser.log")).start();
        try {
            assertThat(process.waitFor(100, TimeUnit.SECONDS)).isTrue();
            System.out.println(java.nio.file.Files.readString(java.nio.file.Path.of("target/bd03-browser.log")));
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        assertThat(db.queryForObject("SELECT count(*) FROM bookings",Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT count(*) FROM payments",Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT count(*) FROM mock_payment_events",Integer.class)).isEqualTo(4);
        assertThat(db.queryForObject("SELECT count(*) FROM mock_payment_completions",Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NULL",Integer.class)).isEqualTo(3);
    }
}
