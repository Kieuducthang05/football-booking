package com.footballbooking.owner.api;

import java.time.Instant;

import com.footballbooking.owner.domain.StadiumApplicationEvidence;

public record StadiumApplicationEvidenceResponse(
		Long id,
		String sourceType,
		String category,
		String title,
		String originalFileName,
		String contentType,
		Long fileSize,
		String externalUrl,
		String status,
		Instant createdAt,
		Instant attachedAt) {

	public static StadiumApplicationEvidenceResponse from(StadiumApplicationEvidence evidence) {
		return new StadiumApplicationEvidenceResponse(
				evidence.getId(), evidence.getSourceType().name(), evidence.getCategory().name(),
				evidence.getTitle(), evidence.getOriginalFileName(), evidence.getContentType(),
				evidence.getFileSize(), evidence.getExternalUrl(), evidence.getStatus().name(),
				evidence.getCreatedAt(), evidence.getAttachedAt());
	}
}
