package com.footballbooking.owner.api;

import com.footballbooking.owner.domain.EvidenceCategory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateStadiumApplicationEvidenceLinkRequest(
		@NotNull EvidenceCategory category,
		@Size(max = 150) String title,
		@NotBlank @Size(max = 2048) String externalUrl) {
}
