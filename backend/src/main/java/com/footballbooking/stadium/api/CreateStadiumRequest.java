package com.footballbooking.stadium.api;

import java.util.List;

import com.footballbooking.owner.api.CreateOwnerEvidenceRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStadiumRequest(
		@NotBlank @Size(max = 150) String businessName,
		@NotBlank @Size(max = 30) String contactPhone,
		@NotBlank @Size(max = 100) String representativeName,
		@NotBlank @Size(max = 150) String contactEmail,
		@Size(max = 1000) String businessDescription,
		@NotBlank @Size(max = 255) String addressLine,
		@NotBlank @Size(max = 100) String ward,
		@Size(max = 100) String district,
		@NotBlank @Size(max = 100) String city,
		@NotBlank @Size(max = 2048) String googleMapsUrl,
		@Size(max = 500) String locationNote,
		@NotNull @Size(max = 10) List<@NotBlank @Size(max = 2048) String> verificationDocuments,
		@Size(max = 10) List<CreateOwnerEvidenceRequest> evidences) {
}
