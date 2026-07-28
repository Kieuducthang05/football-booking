package com.footballbooking.file.api;

import java.time.Instant;

import com.footballbooking.file.application.StoredFileDescriptor;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;

public record StoredFileResponse(
		Long id,
		StoredFilePurpose purpose,
		StoredFileStatus status,
		String originalFileName,
		String contentType,
		long fileSize,
		String checksumSha256,
		Instant expiresAt,
		Instant attachedAt,
		Instant createdAt,
		String contentUrl) {

	public static StoredFileResponse from(StoredFileDescriptor file) {
		return new StoredFileResponse(
				file.id(),
				file.purpose(),
				file.status(),
				file.originalFileName(),
				file.contentType(),
				file.fileSize(),
				file.checksumSha256(),
				file.expiresAt(),
				file.attachedAt(),
				file.createdAt(),
				"/api/files/" + file.id() + "/content");
	}
}
