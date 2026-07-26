package com.footballbooking.owner.api;

import java.time.Instant;

import com.footballbooking.owner.domain.OwnerRequestEvidence;

public record OwnerEvidenceResponse(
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

	public static OwnerEvidenceResponse from(OwnerRequestEvidence evidence) {
		return new OwnerEvidenceResponse(
				evidence.getId(), evidence.getSourceType().name(), evidence.getCategory().name(),
				evidence.getTitle(), evidence.getOriginalFileName(), evidence.getContentType(),
				evidence.getFileSize(), evidence.getExternalUrl(), evidence.getStatus().name(),
				evidence.getCreatedAt(), evidence.getAttachedAt());
	}
}
