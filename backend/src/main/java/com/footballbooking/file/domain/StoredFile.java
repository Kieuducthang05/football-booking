package com.footballbooking.file.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "stored_files")
public class StoredFile {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "uploaded_by", nullable = false, updatable = false)
	private Long uploadedBy;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private StoredFilePurpose purpose;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StoredFileStatus status;

	@Column(name = "original_file_name", nullable = false, length = 255, updatable = false)
	private String originalFileName;

	@Column(name = "content_type", nullable = false, length = 100, updatable = false)
	private String contentType;

	@Column(name = "file_size", nullable = false, updatable = false)
	private long fileSize;

	@Column(name = "storage_key", nullable = false, length = 500, updatable = false)
	private String storageKey;

	@Column(name = "checksum_sha256", nullable = false, length = 64, updatable = false)
	private String checksumSha256;

	@Column(name = "expires_at")
	private Instant expiresAt;

	@Column(name = "attached_at")
	private Instant attachedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	@Column(name = "physical_deleted_at")
	private Instant physicalDeletedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected StoredFile() {
	}

	private StoredFile(
			Long uploadedBy,
			StoredFilePurpose purpose,
			String originalFileName,
			String contentType,
			long fileSize,
			String storageKey,
			String checksumSha256,
			Instant createdAt,
			Instant expiresAt) {
		this.uploadedBy = uploadedBy;
		this.purpose = purpose;
		this.status = StoredFileStatus.TEMPORARY;
		this.originalFileName = originalFileName;
		this.contentType = contentType;
		this.fileSize = fileSize;
		this.storageKey = storageKey;
		this.checksumSha256 = checksumSha256;
		this.createdAt = createdAt;
		this.updatedAt = createdAt;
		this.expiresAt = expiresAt;
	}

	public static StoredFile temporary(
			Long uploadedBy,
			StoredFilePurpose purpose,
			String originalFileName,
			String contentType,
			long fileSize,
			String storageKey,
			String checksumSha256,
			Instant createdAt,
			Instant expiresAt) {
		return new StoredFile(
				uploadedBy,
				purpose,
				originalFileName,
				contentType,
				fileSize,
				storageKey,
				checksumSha256,
				createdAt,
				expiresAt);
	}

	public void attach(Instant attachedAt) {
		if (status != StoredFileStatus.TEMPORARY) {
			throw new IllegalStateException("Only temporary files can be attached");
		}
		status = StoredFileStatus.ATTACHED;
		this.attachedAt = attachedAt;
		expiresAt = null;
		updatedAt = attachedAt;
	}

	public void markDeleted(Instant deletedAt) {
		if (status == StoredFileStatus.DELETED) {
			throw new IllegalStateException("Deleted files cannot be deleted again");
		}
		status = StoredFileStatus.DELETED;
		this.deletedAt = deletedAt;
		updatedAt = deletedAt;
	}

	public Long getId() {
		return id;
	}

	public void recordPhysicalDeletionAttempt(Instant now, boolean succeeded) {
		if (status != StoredFileStatus.DELETED) {
			throw new IllegalStateException("Only deleted files can be physically purged");
		}
		updatedAt = now;
		if (succeeded) physicalDeletedAt = now;
	}

	public Instant getPhysicalDeletedAt() {
		return physicalDeletedAt;
	}

	public Long getUploadedBy() {
		return uploadedBy;
	}

	public StoredFilePurpose getPurpose() {
		return purpose;
	}

	public StoredFileStatus getStatus() {
		return status;
	}

	public String getOriginalFileName() {
		return originalFileName;
	}

	public String getContentType() {
		return contentType;
	}

	public long getFileSize() {
		return fileSize;
	}

	public String getStorageKey() {
		return storageKey;
	}

	public String getChecksumSha256() {
		return checksumSha256;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

	public Instant getAttachedAt() {
		return attachedAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
