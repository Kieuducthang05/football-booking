package com.footballbooking.owner.api;

import java.time.Instant;

import com.footballbooking.owner.domain.StadiumApplicationEvidence;

public record UploadStadiumApplicationEvidenceResponse(
		Long id,
		String sourceType,
		String category,
		String title,
		String originalFileName,
		String contentType,
		Long fileSize,
		String status,
		Instant createdAt) {

	public static UploadStadiumApplicationEvidenceResponse from(StadiumApplicationEvidence evidence) {
		return new UploadStadiumApplicationEvidenceResponse(
				evidence.getId(), evidence.getSourceType().name(), evidence.getCategory().name(),
				evidence.getTitle(), evidence.getOriginalFileName(), evidence.getContentType(),
				evidence.getFileSize(), evidence.getStatus().name(), evidence.getCreatedAt());
	}
}
