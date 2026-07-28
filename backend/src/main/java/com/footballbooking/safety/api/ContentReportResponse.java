package com.footballbooking.safety.api;

import java.time.Instant;

import com.footballbooking.safety.domain.ContentReport;
import com.footballbooking.safety.domain.ContentReportReason;
import com.footballbooking.safety.domain.ContentReportStatus;
import com.footballbooking.safety.domain.ContentReportTargetType;

public record ContentReportResponse(
		Long id,
		Long reporterId,
		ContentReportTargetType targetType,
		Long targetId,
		ContentReportReason reason,
		String description,
		ContentReportStatus status,
		Long reviewedBy,
		String resolution,
		Instant reviewedAt,
		Instant createdAt,
		Instant updatedAt) {

	public static ContentReportResponse from(ContentReport report) {
		return new ContentReportResponse(
				report.getId(),
				report.getReporterId(),
				report.getTargetType(),
				report.getTargetId(),
				report.getReason(),
				report.getDescription(),
				report.getStatus(),
				report.getReviewedBy(),
				report.getResolution(),
				report.getReviewedAt(),
				report.getCreatedAt(),
				report.getUpdatedAt());
	}
}
