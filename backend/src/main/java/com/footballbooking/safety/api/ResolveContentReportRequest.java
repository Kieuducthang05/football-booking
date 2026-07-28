package com.footballbooking.safety.api;

import com.footballbooking.safety.domain.ContentReportStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ResolveContentReportRequest(
		@NotNull ContentReportStatus status,
		@NotBlank @Size(max = 1000) String resolution) {
}
