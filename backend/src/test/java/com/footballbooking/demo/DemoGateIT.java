package com.footballbooking.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.footballbooking.booking.application.BookingAutoCompletionJob;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** npm run test:e2e:demo. Only this test process can advance the injected clock. */
class DemoGateIT extends ExpiryFixture {
    @ParameterizedTest(name = "DT-{0}")
    @ValueSource(ints = {25, 26, 27, 28, 29})
    void browserJourney(int scenario) throws Exception {
        Path dir = Files.createTempDirectory(Path.of("target"), "DT-" + scenario + "-").toAbsolutePath();
        Path log = dir.resolve("browser.log");
        var builder = new ProcessBuilder("node", "node_modules/@playwright/test/cli.js", "test",
                "--config=playwright.demo.config.mjs", "--grep=DT-" + scenario)
                .directory(new File("../frontend")).redirectErrorStream(true).redirectOutput(log.toFile());
        builder.environment().put("DEMO_PORT", Integer.toString(port));
        builder.environment().put("DEMO_DATE", date());
        builder.environment().put("DEMO_DIR", dir.toString());
        var process = builder.start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
            while (process.isAlive() && System.nanoTime() < deadline) {
                for (String signal : new String[]{"expire", "manual", "complete"}) {
                    if (!Files.exists(dir.resolve(signal)) || Files.exists(dir.resolve(signal + ".ok"))) continue;
                    String query = switch (signal) {
                        case "expire" -> "SELECT expires_at FROM bookings";
                        case "manual" -> "SELECT min(end_at) FROM bookings";
                        default -> "SELECT max(end_at) FROM bookings";
                    };
                    clock.now = db.queryForObject(query, Timestamp.class).toInstant();
                    if (signal.equals("expire")) batch(1, 0);
                    if (signal.equals("complete")) context.getBean(BookingAutoCompletionJob.class).completeDueBookings();
                    Files.createFile(dir.resolve(signal + ".ok"));
                }
                process.waitFor(100, TimeUnit.MILLISECONDS);
            }
            assertThat(process.isAlive()).isFalse();
            assertThat(process.exitValue()).isZero();
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            System.out.println(Files.readString(log));
        }

        var rows = db.queryForList("""
            SELECT b.id,b.customer_id,b.status,b.slot_template_id,p.method,p.status AS payment,
                   o.released_at IS NULL AS held,r.amount AS refund,r.status AS refund_state
            FROM bookings b JOIN field_slot_occupancies o ON o.id=b.occupancy_id
            LEFT JOIN payments p ON p.booking_id=b.id LEFT JOIN refunds r ON r.payment_id=p.id ORDER BY b.id
            """);
        System.out.println("DT-" + scenario + " PostgreSQL " + rows);
        int expected = switch (scenario) { case 26,28 -> 2; case 27 -> 5; default -> 1; };
        assertThat(count("bookings")).isEqualTo(expected);
        assertThat(rows).hasSize(expected);
        assertThat(count("field_slot_occupancies")).isEqualTo(expected);
        assertThat(count("field_slot_occupancies WHERE released_at IS NULL"))
                .isEqualTo(scenario == 26 || scenario == 27 || scenario == 29 ? 1 : 0);
        assertThat(count("payment_provider_events")).isZero();
        switch (scenario) {
            case 25 -> {
                assertThat(rows.getFirst()).containsEntry("status","COMPLETED").containsEntry("payment","PAID");
                assertThat(count("booking_status_history WHERE new_status='COMPLETED' AND actor_type='SYSTEM'")).isOne();
                assertThat(count("mock_applied_charges")).isOne();
            }
            case 26 -> {
                released((Long) rows.getFirst().get("id"), "EXPIRED");
                assertThat(rows.getLast()).containsEntry("status","PENDING_PAYMENT").containsEntry("held",true);
                assertThat(count("bookings WHERE customer_id=3 AND slot_template_id=1 AND status='PENDING_PAYMENT'")).isOne();
                assertThat(count("payments")).isZero();
            }
            case 27 -> {
                assertThat(count("bookings WHERE status='CANCELLED'")).isEqualTo(4);
                assertThat(count("refunds WHERE status='REFUNDED' AND amount=75000")).isOne();
                assertThat(count("refunds WHERE status='REFUNDED' AND amount=150000")).isEqualTo(2);
                assertThat(count("mock_payment_callbacks")).isOne();
                assertThat(rows.getLast()).containsEntry("status","PENDING_PAYMENT").containsEntry("held",true);
                assertThat(count("bookings WHERE customer_id=3 AND slot_template_id=1 AND status='PENDING_PAYMENT'")).isOne();
            }
            case 28 -> {
                assertThat(count("bookings WHERE status='COMPLETED' AND completed_at=end_at AND cancellation_policy_version=2")).isEqualTo(2);
                assertThat(count("booking_status_history WHERE transition_source='OWNER_OFFLINE_COMPLETION'")).isOne();
                assertThat(count("booking_status_history WHERE new_status='COMPLETED' AND actor_type='SYSTEM'")).isOne();
                assertThat(count("cash_collections WHERE actor_id=1 AND amount=150000")).isOne();
                assertThat(rows.getLast()).containsEntry("payment","UNPAID");
                assertThat(count("stadium_cancellation_policies WHERE version=2")).isOne();
            }
            case 29 -> {
                assertThat(rows.getFirst()).containsEntry("status","CONFIRMED").containsEntry("held",true);
                assertThat(count("payments WHERE status='PAID' AND amount=150000")).isOne();
                assertThat(count("mock_payment_attempts")).isOne();
                assertThat(count("mock_applied_charges")).isOne();
            }
        }
    }
}
