package com.footballbooking.pricing.api;

import com.footballbooking.pricing.domain.FieldSlotPlanStatus;

import jakarta.validation.constraints.NotNull;

public record ChangeSlotPlanStatusRequest(
		@NotNull FieldSlotPlanStatus status,
		@NotNull Long version) {
}
