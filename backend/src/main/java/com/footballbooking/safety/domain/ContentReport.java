package com.footballbooking.safety.domain;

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
@Table(name = "content_reports")
public class ContentReport {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "reporter_id", nullable = false, updatable = false)
	private Long reporterId;

	@Enumerated(EnumType.STRING)
	@Column(name = "target_type", nullable = false, length = 30, updatable = false)
	private ContentReportTargetType targetType;

	@Column(name = "target_id", nullable = false, updatable = false)
	private Long targetId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30, updatable = false)
	private ContentReportReason reason;

	@Column(length = 1000, updatable = false)
	private String description;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ContentReportStatus status;

	@Column(name = "reviewed_by")
	private Long reviewedBy;

	@Column(length = 1000)
	private String resolution;

	@Column(name = "reviewed_at")
	private Instant reviewedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected ContentReport() {
	}

	private ContentReport(
			Long reporterId,
			ContentReportTargetType targetType,
			Long targetId,
			ContentReportReason reason,
			String description,
			Instant createdAt) {
		this.reporterId = reporterId;
		this.targetType = targetType;
		this.targetId = targetId;
		this.reason = reason;
		this.description = description;
		this.status = ContentReportStatus.PENDING;
		this.createdAt = createdAt;
		this.updatedAt = createdAt;
	}

	public static ContentReport create(
			Long reporterId,
			ContentReportTargetType targetType,
			Long targetId,
			ContentReportReason reason,
			String description,
			Instant createdAt) {
		return new ContentReport(reporterId, targetType, targetId, reason, description, createdAt);
	}

	public void resolve(
			ContentReportStatus finalStatus,
			Long reviewedBy,
			String resolution,
			Instant reviewedAt) {
		if (status.isFinal() || !finalStatus.isFinal()) {
			throw new IllegalStateException("Content report cannot transition to the requested status");
		}
		status = finalStatus;
		this.reviewedBy = reviewedBy;
		this.resolution = resolution;
		this.reviewedAt = reviewedAt;
		updatedAt = reviewedAt;
	}

	public Long getId() {
		return id;
	}

	public Long getReporterId() {
		return reporterId;
	}

	public ContentReportTargetType getTargetType() {
		return targetType;
	}

	public Long getTargetId() {
		return targetId;
	}

	public ContentReportReason getReason() {
		return reason;
	}

	public String getDescription() {
		return description;
	}

	public ContentReportStatus getStatus() {
		return status;
	}

	public Long getReviewedBy() {
		return reviewedBy;
	}

	public String getResolution() {
		return resolution;
	}

	public Instant getReviewedAt() {
		return reviewedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
