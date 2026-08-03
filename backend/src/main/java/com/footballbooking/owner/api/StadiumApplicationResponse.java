package com.footballbooking.owner.api;

import java.time.Instant;
import java.util.List;

import com.footballbooking.owner.domain.StadiumApplication;
import com.footballbooking.owner.domain.StadiumApplicationStatus;
import com.footballbooking.user.domain.UserRole;

public record StadiumApplicationResponse(
		Long id,
		Long userId,
		UserRole applicantRole,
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
		List<StadiumApplicationEvidenceResponse> evidences,
		StadiumApplicationStatus status,
		Long reviewedBy,
		Instant reviewedAt,
		String rejectionReason,
		Instant createdAt,
		Instant updatedAt) {

	public static StadiumApplicationResponse from(StadiumApplication application) {
		return new StadiumApplicationResponse(
				application.getId(),
				application.getUser().getId(),
				application.getUser().getRole(),
				application.getBusinessName(),
				application.getContactPhone(),
				application.getRepresentativeName(),
				application.getContactEmail(),
				application.getBusinessDescription(),
				application.getAddressLine(),
				application.getWard(),
				application.getDistrict(),
				application.getCity(),
				application.getGoogleMapsUrl(),
				application.getLocationNote(),
				List.copyOf(application.getVerificationDocuments()),
				application.getEvidences().stream().map(StadiumApplicationEvidenceResponse::from).toList(),
				application.getStatus(),
				application.getReviewedBy() == null ? null : application.getReviewedBy().getId(),
				application.getReviewedAt(),
				application.getRejectionReason(),
				application.getCreatedAt(),
				application.getUpdatedAt());
	}
}
