package com.footballbooking.demo;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.footballbooking.config.security.CurrentUserProvider;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
public class DemoRefundController {
    private final DemoRefundStore store;
    private final DemoRefundWorker worker;
    private final CurrentUserProvider users;

    public DemoRefundController(DemoRefundStore store, DemoRefundWorker worker, CurrentUserProvider users) {
        this.store = store;
        this.worker = worker;
        this.users = users;
    }

    public enum Outcome { ACK_SUCCESS, FAILURE, TIMEOUT }

    public record Observation(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,96}") String commandKey,
            @NotNull Outcome outcome, UUID retryOf) {
        @JsonAnySetter public void reject(String name, Object value) {
            throw new IllegalArgumentException("Unknown observation field");
        }
    }

    public record CashAck(@NotBlank @Pattern(regexp="[A-Za-z0-9_-]{8,96}") String commandKey,
            @NotBlank @Size(max=96) String reference) {
        @JsonAnySetter public void reject(String name, Object value) {
            throw new IllegalArgumentException("Unknown cash acknowledgement field");
        }
    }

    private static final String ERRORS = "400 malformed or extra fields, 401 login required, 403 role, "
        + "404 absent/foreign intent, 409 REFUND_METHOD_INVALID, REFUND_PAID_SOURCE_INVALID, REFUND_FINAL or REFUND_KEY_CONFLICT.";

    @PostMapping("/api/demo/refunds/{id}/observations")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary="Queue immutable MOCK evidence for an existing dispatch",
        description=ERRORS+" 409 REFUND_AWAITING_DISPATCH or REFUND_RETRY_INVALID. After applied failure/timeout set retryOf to the latest eventId. Same key and payload replay the receipt.")
    public DemoRefundStore.Receipt observe(@PathVariable long id, @Valid @RequestBody Observation command) {
        return store.observe(id,users.requireUserId(),command);
    }

    @GetMapping("/api/demo/refunds/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    @Operation(summary="Read MOCK intent, dispatch, observations and current refund status",description=ERRORS)
    public DemoRefundStore.State state(@PathVariable long id) {
        return store.state(id);
    }

    @PostMapping("/api/demo/jobs/refund/run")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary="Run one batch of up to 20 due MOCK refund jobs")
    public DemoRefundWorker.Batch run() {
        return worker.run();
    }

    @PostMapping("/api/owner/refunds/{id}/acknowledge-cash")
    @PreAuthorize("hasRole('OWNER')")
    @Transactional
    @Operation(summary="Stadium owner confirms delivery of the reserved offline CASH amount",
        description=ERRORS+" Same key and receipt reference replay the original acknowledgement.")
    public DemoRefundStore.Receipt acknowledge(@PathVariable long id, @Valid @RequestBody CashAck command) {
        return store.acknowledge(id,users.requireUserId(),command);
    }
}
