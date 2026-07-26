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
		String representativeName,
		String contactEmail,
		String businessDescription,
		String addressLine,
		String ward,
		String district,
		String city,
		String googleMapsUrl,
		String locationNote,
		List<String> verificationDocuments,
		List<OwnerEvidenceResponse> evidences,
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
				request.getRepresentativeName(),
				request.getContactEmail(),
				request.getBusinessDescription(),
				request.getAddressLine(),
				request.getWard(),
				request.getDistrict(),
				request.getCity(),
				request.getGoogleMapsUrl(),
				request.getLocationNote(),
				List.copyOf(request.getVerificationDocuments()),
				request.getEvidences().stream().map(OwnerEvidenceResponse::from).toList(),
				request.getStatus(),
				request.getReviewedBy() == null ? null : request.getReviewedBy().getId(),
				request.getReviewedAt(),
				request.getRejectionReason(),
				request.getCreatedAt(),
				request.getUpdatedAt());
	}
}
