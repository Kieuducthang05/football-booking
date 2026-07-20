package com.footballbooking.booking.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectBookingRequest(
		@NotBlank(message = "Reason is required")
		@Size(max = 1000, message = "Reason must not exceed 1000 characters")
		String reason) {
}

