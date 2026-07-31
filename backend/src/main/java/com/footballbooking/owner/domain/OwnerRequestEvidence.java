package com.footballbooking.owner.domain;

import java.time.Instant;

import com.footballbooking.user.domain.User;
import com.footballbooking.stadium.domain.Stadium;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "owner_request_evidences")
public class OwnerRequestEvidence {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "owner_request_id")
	private OwnerRequest ownerRequest;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "stadium_id")
	private Stadium stadium;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "uploaded_by", nullable = false)
	private User uploadedBy;

	@Enumerated(EnumType.STRING)
	@Column(name = "source_type", nullable = false, length = 10)
	private EvidenceSourceType sourceType;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private EvidenceCategory category;

	@Column(length = 150)
	private String title;

	@Column(name = "original_file_name", length = 255)
	private String originalFileName;

	@Column(name = "content_type", length = 100)
	private String contentType;

	@Column(name = "file_size")
	private Long fileSize;

	@Column(name = "storage_key", length = 500)
	private String storageKey;

	@Column(name = "external_url", length = 2048)
	private String externalUrl;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private EvidenceStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "attached_at")
	private Instant attachedAt;

	protected OwnerRequestEvidence() {
	}

	private OwnerRequestEvidence(
			User uploadedBy,
			EvidenceSourceType sourceType,
			EvidenceCategory category,
			String title,
			String originalFileName,
			String contentType,
			Long fileSize,
			String storageKey,
			String externalUrl) {
		this.uploadedBy = uploadedBy;
		this.sourceType = sourceType;
		this.category = category;
		this.title = title;
		this.originalFileName = originalFileName;
		this.contentType = contentType;
		this.fileSize = fileSize;
		this.storageKey = storageKey;
		this.externalUrl = externalUrl;
		this.status = EvidenceStatus.TEMPORARY;
		this.createdAt = Instant.now();
	}

	public static OwnerRequestEvidence file(User user, EvidenceCategory category, String title,
			String originalFileName, String contentType, long fileSize, String storageKey) {
		return new OwnerRequestEvidence(user, EvidenceSourceType.FILE, category, title,
				originalFileName, contentType, fileSize, storageKey, null);
	}

	public static OwnerRequestEvidence link(User user, EvidenceCategory category, String title, String externalUrl) {
		return new OwnerRequestEvidence(user, EvidenceSourceType.LINK, category, title,
				null, null, null, null, externalUrl);
	}

	public void attachTo(OwnerRequest ownerRequest, Instant attachedAt) {
		if (status != EvidenceStatus.TEMPORARY || this.ownerRequest != null || stadium != null) {
			throw new IllegalStateException("Evidence is no longer available");
		}
		this.ownerRequest = ownerRequest;
		this.status = EvidenceStatus.ATTACHED;
		this.attachedAt = attachedAt;
	}

	public void attachTo(Stadium stadium, Instant attachedAt) {
		if (status != EvidenceStatus.TEMPORARY || ownerRequest != null || this.stadium != null) {
			throw new IllegalStateException("Evidence is no longer available");
		}
		this.stadium = stadium;
		this.status = EvidenceStatus.ATTACHED;
		this.attachedAt = attachedAt;
	}

	public void linkTo(Stadium stadium) {
		if (status != EvidenceStatus.ATTACHED || this.stadium != null) {
			throw new IllegalStateException("Evidence cannot be linked to a stadium");
		}
		this.stadium = stadium;
	}

	public void markDeleted() {
		if (ownerRequest != null || stadium != null || status != EvidenceStatus.TEMPORARY) {
			throw new IllegalStateException("Only temporary evidence can be deleted");
		}
		status = EvidenceStatus.DELETED;
	}

	public Long getId() { return id; }
	public OwnerRequest getOwnerRequest() { return ownerRequest; }
	public Stadium getStadium() { return stadium; }
	public User getUploadedBy() { return uploadedBy; }
	public EvidenceSourceType getSourceType() { return sourceType; }
	public EvidenceCategory getCategory() { return category; }
	public String getTitle() { return title; }
	public String getOriginalFileName() { return originalFileName; }
	public String getContentType() { return contentType; }
	public Long getFileSize() { return fileSize; }
	public String getStorageKey() { return storageKey; }
	public String getExternalUrl() { return externalUrl; }
	public EvidenceStatus getStatus() { return status; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getAttachedAt() { return attachedAt; }
}
