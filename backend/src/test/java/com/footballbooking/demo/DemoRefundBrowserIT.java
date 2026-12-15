package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

class DemoRefundBrowserIT extends DemoHttpFixture {
    @Test void customerReadsRefundWhileAdminSuppliesEvidence(@Autowired TransactionTemplate transaction,
            @Autowired DemoRefundStore store) throws Exception {
        publishSlots();
        var created = call("POST","/api/bookings",customer,"""
            {"fieldId":1,"slotTemplateId":1,"bookingDate":"%s","contactName":"Demo","contactPhone":"+84901234567"}
            """.formatted(date()));
        assertThat(created.statusCode()).isEqualTo(201);
        long booking = json.readTree(created.body()).get("id").asLong();
        var checkout = call("POST","/api/demo/bookings/"+booking+"/checkout",customer,cmd("SUCCESS","browser_1",null));
        assertThat(checkout.statusCode()).isEqualTo(200);
        long payment = json.readTree(checkout.body()).get("paymentId").asLong();
        Long refund = transaction.execute(tx -> store.reserve(booking,payment,75000,"browser").orElseThrow());
        File log = new File("target/bd04-browser.log");
        var process = new ProcessBuilder("node","refund-demo.mjs",Integer.toString(port),Long.toString(booking),refund.toString())
                .directory(new File("../frontend")).redirectErrorStream(true).redirectOutput(log).start();
        try {
            assertThat(process.waitFor(90,TimeUnit.SECONDS)).isTrue();
            System.out.println(Files.readString(log.toPath()));
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
        assertThat(db.queryForObject("SELECT count(*) FROM refunds WHERE status='REFUNDED' AND amount=75000",Integer.class)).isOne();
        assertThat(db.queryForObject("SELECT count(*) FROM demo_refund_applications",Integer.class)).isEqualTo(3);
    }
}
