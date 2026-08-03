package com.footballbooking.owner.api;

import com.footballbooking.owner.domain.EvidenceCategory;
import com.footballbooking.owner.domain.EvidenceSourceType;

public record CreateStadiumApplicationEvidenceRequest(
		EvidenceSourceType sourceType,
		EvidenceCategory category,
		String title,
		Long fileId,
		String externalUrl) {
}
