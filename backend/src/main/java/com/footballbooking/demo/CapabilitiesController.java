package com.footballbooking.demo;

import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.Operation;

@RestController
public class CapabilitiesController {
    public static final String LABEL = "Thanh toán mô phỏng — không phát sinh giao dịch thật";
    private final Environment env;
    public CapabilitiesController(Environment env) { this.env = env; }

    @GetMapping("/api/capabilities")
    @Operation(summary = "Payment capabilities; observation storage does not imply checkout or payment confirmation")
    public Capabilities capabilities() {
        return current(env);
    }

    public static Capabilities current(Environment env) {
        boolean demo = env.matchesProfiles("demo");
        boolean observations = demo && env.getProperty("app.payment.mock.enabled", Boolean.class, false);
        return new Capabilities(demo ? "MOCK" : "VNPAY", observations, observations, observations, observations,
                observations, demo ? LABEL : null);
    }

    public record Capabilities(String paymentMode, boolean mockObservations, boolean mockCheckout,
            boolean mockRefunds, boolean cashRefundAcknowledgement, boolean bookingCancellation, String demoLabel) {}
}
