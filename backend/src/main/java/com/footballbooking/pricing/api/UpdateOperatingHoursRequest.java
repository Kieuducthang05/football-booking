package com.footballbooking.pricing.api;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateOperatingHoursRequest(
		@NotNull @Size(min = 7, max = 7) List<@NotNull @Valid OperatingHoursItemRequest> hours) {
}
