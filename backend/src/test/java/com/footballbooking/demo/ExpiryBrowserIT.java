package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class ExpiryBrowserIT extends ExpiryFixture {
    @Test void latePaymentAndReviewAfterReload() throws Exception {
        long id=create(1,customer);
        var failed=checkout(id,cmd("FAILURE","failure_01",null));
        var pending=checkout(id,cmd("TIMEOUT","timeout_01",failed.get("attemptId").asText()));
        clock.now=deadline(id);
        batch(1,0);
        long replacement=create(1,foreign);
        post(callback(pending),success);
        post(callback(failed),cmd("SUCCESS","other_001",null));
        post(callback(pending),cmd("TIMEOUT","unknown_01",null));
        var log=new File("target/bd06-browser.log");
        var process=new ProcessBuilder("node","expiry-demo.mjs",Integer.toString(port),Long.toString(id))
                .directory(new File("../frontend")).redirectErrorStream(true).redirectOutput(log).start();
        try {
            assertThat(process.waitFor(90,TimeUnit.SECONDS)).isTrue();
            System.out.println(java.nio.file.Files.readString(log.toPath()));
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        full(id);
        released(id,"EXPIRED");
        assertThat(count("bookings WHERE id=? AND status='PENDING_PAYMENT'",replacement)).isOne();
    }
}
