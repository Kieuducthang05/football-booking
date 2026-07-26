package com.footballbooking.owner.api;

import java.time.Instant;

import com.footballbooking.owner.domain.OwnerRequestEvidence;

public record UploadOwnerEvidenceResponse(
		Long id,
		String sourceType,
		String category,
		String title,
		String originalFileName,
		String contentType,
		Long fileSize,
		String status,
		Instant createdAt) {

	public static UploadOwnerEvidenceResponse from(OwnerRequestEvidence evidence) {
		return new UploadOwnerEvidenceResponse(
				evidence.getId(), evidence.getSourceType().name(), evidence.getCategory().name(),
				evidence.getTitle(), evidence.getOriginalFileName(), evidence.getContentType(),
				evidence.getFileSize(), evidence.getStatus().name(), evidence.getCreatedAt());
	}
}
