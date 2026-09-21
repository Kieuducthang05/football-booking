package com.footballbooking.booking.api;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateOwnerOfflineBookingRequest(
		@NotNull @Positive Long customerId,
		@NotNull @Positive Long fieldId,
		@NotNull LocalDate bookingDate,
		@NotNull @Positive Long slotTemplateId,
		@NotBlank @Size(max = 100) String contactName,
		@NotBlank
		@Pattern(regexp = "^\\+[1-9][0-9]{7,14}$", message = "must use E.164 format")
		String contactPhone,
		@Size(max = 1000) String notes) {
}
