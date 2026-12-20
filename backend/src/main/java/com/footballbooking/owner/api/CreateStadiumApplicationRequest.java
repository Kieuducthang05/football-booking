package com.footballbooking.owner.api;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStadiumApplicationRequest(
		@NotBlank @Size(max = 150) String businessName,
		@NotBlank @Size(max = 30) String contactPhone,
		@Size(max = 100) String representativeName,
		@Size(max = 150) String contactEmail,
		@Size(max = 1000) String businessDescription,
		@Size(max = 255) String addressLine,
		@Size(max = 100) String ward,
		@Size(max = 100) String district,
		@Size(max = 100) String city,
		@Size(max = 2048) String googleMapsUrl,
		@Size(max = 500) String locationNote,
		@NotNull @Size(max = 10) List<@NotBlank @Size(max = 2048) String> verificationDocuments,
		@Size(max = 10) List<@Valid CreateStadiumApplicationEvidenceRequest> evidences) {
}
