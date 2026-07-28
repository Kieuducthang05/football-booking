package com.footballbooking.safety.api;

import com.footballbooking.safety.domain.ContentReportReason;
import com.footballbooking.safety.domain.ContentReportTargetType;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateContentReportRequest(
		@NotNull ContentReportTargetType targetType,
		@NotNull @Positive Long targetId,
		@NotNull ContentReportReason reason,
		@Size(max = 1000) String description) {
}
