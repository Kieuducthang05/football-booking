package com.footballbooking.admin.domain;

import java.time.Instant;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Immutable
@Table(name = "admin_audit_logs")
public class AdminAuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "admin_id", nullable = false)
	private Long adminId;

	@Column(nullable = false, length = 100)
	private String action;

	@Column(name = "target_type", nullable = false, length = 50)
	private String targetType;

	@Column(name = "target_id", nullable = false)
	private Long targetId;

	@Column(name = "old_value", columnDefinition = "text")
	private String oldValue;

	@Column(name = "new_value", columnDefinition = "text")
	private String newValue;

	@Column(length = 1000)
	private String reason;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected AdminAuditLog() {
	}

	private AdminAuditLog(
			Long adminId,
			String action,
			String targetType,
			Long targetId,
			String oldValue,
			String newValue,
			String reason,
			Instant createdAt) {
		this.adminId = adminId;
		this.action = action;
		this.targetType = targetType;
		this.targetId = targetId;
		this.oldValue = oldValue;
		this.newValue = newValue;
		this.reason = reason;
		this.createdAt = createdAt;
	}

	public static AdminAuditLog record(
			Long adminId,
			String action,
			String targetType,
			Long targetId,
			String oldValue,
			String newValue,
			String reason,
			Instant createdAt) {
		return new AdminAuditLog(
				adminId,
				action,
				targetType,
				targetId,
				oldValue,
				newValue,
				reason,
				createdAt);
	}

	public Long getId() {
		return id;
	}

	public Long getAdminId() {
		return adminId;
	}

	public String getAction() {
		return action;
	}

	public String getTargetType() {
		return targetType;
	}

	public Long getTargetId() {
		return targetId;
	}

	public String getOldValue() {
		return oldValue;
	}

	public String getNewValue() {
		return newValue;
	}

	public String getReason() {
		return reason;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
