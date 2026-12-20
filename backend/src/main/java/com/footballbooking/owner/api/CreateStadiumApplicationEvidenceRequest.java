package com.footballbooking.owner.api;

import jakarta.validation.constraints.Size;

import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.domain.EvidenceSourceType;

public record CreateStadiumApplicationEvidenceRequest(
		EvidenceSourceType sourceType,
		EvidenceCategory category,
		String title,
		Long fileId,
		@Size(max = 2048) String externalUrl) {
}
