package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class CancellationBrowserIT extends DemoHttpFixture {
    @Test void pendingPartialAndOwnerFullThroughDetailPages() throws Exception {
        publishSlots();
        var ids = new String[3];
        for (int i=0;i<ids.length;i++) {
            var result = call("POST","/api/bookings",customer,"""
                {"fieldId":1,"slotTemplateId":%d,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"}
                """.formatted(i+1,date()));
            assertThat(result.statusCode()).isEqualTo(201);
            ids[i] = json.readTree(result.body()).get("id").asText();
            if (i>0) assertThat(call("POST","/api/demo/bookings/"+ids[i]+"/checkout",customer,
                    cmd("SUCCESS","browser_"+i,null)).statusCode()).isEqualTo(200);
        }
        File log = new File("target/bd05-browser.log");
        var process = new ProcessBuilder("node","cancel-demo.mjs",Integer.toString(port),ids[0],ids[1],ids[2])
                .directory(new File("../frontend")).redirectErrorStream(true).redirectOutput(log).start();
        try {
            assertThat(process.waitFor(90, TimeUnit.SECONDS)).isTrue();
            System.out.println(Files.readString(log.toPath()));
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        assertThat(db.queryForList("SELECT amount FROM refunds ORDER BY amount",Long.class))
                .containsExactly(75000L,150000L);
        assertThat(db.queryForObject("SELECT count(*) FROM field_slot_occupancies WHERE released_at IS NOT NULL",
                Integer.class)).isEqualTo(3);
        assertThat(db.queryForObject("SELECT count(*) FROM booking_status_history WHERE reason='Pitch repair'",
                Integer.class)).isOne();
    }
}
