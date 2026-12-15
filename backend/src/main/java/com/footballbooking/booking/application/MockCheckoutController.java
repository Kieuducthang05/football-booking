package com.footballbooking.booking.application;

import com.footballbooking.demo.MockObservationController.Command;
import com.footballbooking.demo.MockObservationController.Observation;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("demo")
@ConditionalOnProperty(name = "app.payment.mock.enabled", havingValue = "true")
public class MockCheckoutController {
    private final MockPaymentService service;
    private final DemoExpiryWorker worker;

    public MockCheckoutController(MockPaymentService service, DemoExpiryWorker worker) {
        this.service = service;
        this.worker = worker;
    }

    @PostMapping("/api/demo/jobs/expiry/run")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary="Expire one bounded batch of due online demo bookings")
    public DemoExpiryWorker.Batch expire() {
        return worker.run();
    }

    @PostMapping("/api/demo/bookings/{bookingId}/checkout")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary = "Simulate customer checkout on a fixed online booking",
        description = """
            400 invalid command or extra fields, 401 missing login, 403 wrong role, 404 foreign booking.
            409 MOCK_PAYMENT_NOT_OPEN, MOCK_PAYMENT_REQUIRED, MOCK_COMMAND_CONFLICT, MOCK_RETRY_INVALID,
            MOCK_ATTEMPT_UNRESOLVED or inconsistent snapshot/occupancy. Same key and payload reuses evidence.
            FAILURE permits a new key with retryOf. TIMEOUT remains pending. SUCCESS confirms before expiry. Late redelivery reserves a full refund.
            """)
    public Observation checkout(@PathVariable long bookingId, @Valid @RequestBody Command command) {
        return service.checkout(bookingId, command);
    }
}
