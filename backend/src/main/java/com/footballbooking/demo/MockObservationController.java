package com.footballbooking.demo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import com.fasterxml.jackson.annotation.JsonAnySetter;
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

    public MockObservationController(MockObservationStore store) {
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
            String commandKey, String effectStatus, Instant observedAt) {}

    @GetMapping
    @Transactional(readOnly=true)
    @Operation(summary="Read durable MOCK observations owned by the customer")
    public List<Observation> list(@PathVariable long paymentId) {
        return store.list(paymentId);
    }

    @PostMapping
    @Transactional
    @Operation(summary="Persist a MOCK observation only; never marks paid or confirms a booking",
        description="400 invalid/unknown payload; 401 unauthenticated; 403 wrong role; 404 foreign object; 409 non-MOCK, finalized, expired, conflicting key or unresolved attempt. Same key+payload replays identity. New attempt requires FAILURE and retryOf. TIMEOUT/SUCCESS block a new charge. No automatic retry or provider I/O.")
    public Observation observe(@PathVariable long paymentId, @Valid @RequestBody Command command) {
        return store.observe(paymentId, command);
    }
}
