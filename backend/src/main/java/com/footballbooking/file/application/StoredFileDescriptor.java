package com.footballbooking.file.application;

import java.time.Instant;

import com.footballbooking.file.domain.StoredFile;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;

public record StoredFileDescriptor(
		Long id,
		Long uploadedBy,
		StoredFilePurpose purpose,
		StoredFileStatus status,
		String originalFileName,
		String contentType,
		long fileSize,
		String checksumSha256,
		Instant expiresAt,
		Instant attachedAt,
		Instant createdAt) {

	public static StoredFileDescriptor from(StoredFile file) {
		return new StoredFileDescriptor(
				file.getId(),
				file.getUploadedBy(),
				file.getPurpose(),
				file.getStatus(),
				file.getOriginalFileName(),
				file.getContentType(),
				file.getFileSize(),
				file.getChecksumSha256(),
				file.getExpiresAt(),
				file.getAttachedAt(),
				file.getCreatedAt());
	}
}
