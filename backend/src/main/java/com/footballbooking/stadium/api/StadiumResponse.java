package com.footballbooking.stadium.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.footballbooking.owner.api.OwnerEvidenceResponse;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;

public record StadiumResponse(
		Long id,
		Long ownerId,
		String name,
		String description,
		String address,
		String ward,
		String district,
		String city,
		BigDecimal latitude,
		BigDecimal longitude,
		String phone,
		String representativeName,
		String contactEmail,
		String googleMapsUrl,
		String locationNote,
		List<String> verificationDocuments,
		List<OwnerEvidenceResponse> evidences,
		StadiumStatus status,
		Long reviewedBy,
		Instant reviewedAt,
		String rejectionReason,
		Long sourceOwnerRequestId,
		Instant createdAt,
		Instant updatedAt) {

	public static StadiumResponse from(Stadium stadium) {
		return new StadiumResponse(
				stadium.getId(),
				stadium.getOwner().getId(),
				stadium.getName(),
				stadium.getDescription(),
				stadium.getAddress(),
				stadium.getWard(),
				stadium.getDistrict(),
				stadium.getCity(),
				stadium.getLatitude(),
				stadium.getLongitude(),
				stadium.getPhone(),
				stadium.getRepresentativeName(),
				stadium.getContactEmail(),
				stadium.getGoogleMapsUrl(),
				stadium.getLocationNote(),
				List.copyOf(stadium.getVerificationDocuments()),
				stadium.getEvidences().stream().map(OwnerEvidenceResponse::from).toList(),
				stadium.getStatus(),
				stadium.getReviewedBy() == null ? null : stadium.getReviewedBy().getId(),
				stadium.getReviewedAt(),
				stadium.getRejectionReason(),
				stadium.getSourceOwnerRequestId(),
				stadium.getCreatedAt(),
				stadium.getUpdatedAt());
	}
}
