package com.footballbooking.owner.api;

import java.time.Instant;
import java.util.List;

import com.footballbooking.owner.domain.OwnerRequest;
import com.footballbooking.owner.domain.OwnerRequestStatus;

public record OwnerRequestResponse(
		Long id,
		Long userId,
		String businessName,
		String contactPhone,
		List<String> verificationDocuments,
		OwnerRequestStatus status,
		Long reviewedBy,
		Instant reviewedAt,
		String rejectionReason,
		Instant createdAt,
		Instant updatedAt) {

	public static OwnerRequestResponse from(OwnerRequest request) {
		return new OwnerRequestResponse(
				request.getId(),
				request.getUser().getId(),
				request.getBusinessName(),
				request.getContactPhone(),
				List.copyOf(request.getVerificationDocuments()),
				request.getStatus(),
				request.getReviewedBy() == null ? null : request.getReviewedBy().getId(),
				request.getReviewedAt(),
				request.getRejectionReason(),
				request.getCreatedAt(),
				request.getUpdatedAt());
	}
}
