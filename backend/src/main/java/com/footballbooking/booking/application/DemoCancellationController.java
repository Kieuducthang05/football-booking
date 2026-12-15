package com.footballbooking.booking.application;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.footballbooking.booking.api.BookingResponse;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("demo")
@ConditionalOnProperty(name="app.payment.mock.enabled", havingValue="true")
public class DemoCancellationController {
    private final DemoCancellationService cancellations;

    public DemoCancellationController(DemoCancellationService cancellations) {
        this.cancellations = cancellations;
    }

    @GetMapping("/api/bookings/{id}/cancellation-preview")
    @PreAuthorize("hasRole('CUSTOMER')")
    @Operation(summary="Preview my snapshot-based VND refund", description=DemoCancellationService.ERRORS)
    public DemoCancellationService.Preview customerPreview(@PathVariable long id) {
        return cancellations.preview(id, false);
    }

    @GetMapping("/api/owner/bookings/{id}/cancellation-preview")
    @PreAuthorize("hasRole('OWNER')")
    @Operation(summary="Preview stadium cancellation and remaining VND refund", description=DemoCancellationService.ERRORS)
    public DemoCancellationService.Preview ownerPreview(@PathVariable long id) {
        return cancellations.preview(id, true);
    }

    public record Reason(@NotBlank @Size(max=500) String reason) {
        @JsonAnySetter public void reject(String name, Object value) {
            throw new IllegalArgumentException("Unknown cancellation field");
        }
    }

    @PatchMapping("/api/owner/bookings/{id}/cancel")
    @PreAuthorize("hasRole('OWNER')")
    @Operation(summary="Cancel a confirmed booking for my stadium", description=DemoCancellationService.ERRORS)
    public BookingResponse ownerCancel(@PathVariable long id, @Valid @RequestBody Reason body,
            @RequestHeader(value="Cancellation-Preview", required=false) String expected) {
        return cancellations.cancel(id, body.reason(), expected);
    }
}
