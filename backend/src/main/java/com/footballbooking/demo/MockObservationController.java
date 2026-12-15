package com.footballbooking.demo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.footballbooking.booking.application.MockPaymentService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.Operation;

@RestController
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
@RequestMapping("/api/demo/payments/{paymentId}/observations")
@PreAuthorize("hasRole('CUSTOMER')")
public class MockObservationController {
    private final MockObservationStore store;
    private final MockPaymentService service;

    public MockObservationController(MockObservationStore store,
            MockPaymentService service) {
        this.service = service;
        this.store = store;
    }

    public enum Outcome { SUCCESS, FAILURE, TIMEOUT }
    public record Command(@NotNull Outcome outcome,
            @NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,96}") String commandKey, UUID retryOf) {
        @JsonAnySetter public void rejectUnknown(String name, Object value) {
            throw new IllegalArgumentException("Unknown mock observation field: " + name);
        }
    }
    public record Observation(UUID attemptId, UUID eventId, long paymentId, long bookingId,
            BigDecimal amount, String currency, String provenance, Outcome outcome, UUID retryOf,
            String commandKey, String effectStatus, Instant observedAt, boolean callback) {}

    @GetMapping
    @Transactional(readOnly=true)
    @Operation(summary="Read durable MOCK observations owned by the customer")
    public List<Observation> list(@PathVariable long paymentId) {
        return store.history(paymentId);
    }

    @PostMapping
    @Transactional
    @Operation(summary="Record a MOCK observation or deliver a result for an existing attempt",
        description="""
            Without attemptId record an attempt while open. Redeliver an unapplied SUCCESS after closure to settle it. With attemptId deliver a callback (no retryOf).
            SUCCESS applies once, confirms before expiry or reserves full refund after cancellation/expiry.
            Other paid identities require review. 400 invalid body, 401 login, 403 role, 404 foreign object,
            409 non-MOCK, conflicting key, unknown attempt, closed checkout or unresolved retry.
            """)
    public Observation observe(@PathVariable long paymentId, @Valid @RequestBody Command command,
            @RequestParam(required=false) UUID attemptId) {
        return service.observe(paymentId, command, attemptId);
    }
}
