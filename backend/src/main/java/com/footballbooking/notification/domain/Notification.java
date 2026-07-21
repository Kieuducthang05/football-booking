package com.footballbooking.notification.domain;

import java.time.Instant;

import com.footballbooking.user.domain.User;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "notifications")
public class Notification {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 50)
	private NotificationType type;

	@Column(nullable = false, length = 200)
	private String title;

	@Column(nullable = false, length = 1000)
	private String message;

	@Column(name = "reference_type", length = 50)
	private String referenceType;

	@Column(name = "reference_id")
	private Long referenceId;

	@Column(name = "read_at")
	private Instant readAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected Notification() {
	}

	private Notification(
			User user,
			NotificationType type,
			String title,
			String message,
			String referenceType,
			Long referenceId) {
		this.user = user;
		this.type = type;
		this.title = title;
		this.message = message;
		this.referenceType = referenceType;
		this.referenceId = referenceId;
	}

	public static Notification create(
			User user,
			NotificationType type,
			String title,
			String message,
			String referenceType,
			Long referenceId) {
		return new Notification(user, type, title, message, referenceType, referenceId);
	}

	@PrePersist
	void prePersist() {
		createdAt = Instant.now();
	}

	public boolean markRead(Instant occurredAt) {
		if (readAt != null) {
			return false;
		}
		readAt = occurredAt;
		return true;
	}

	public Long getId() {
		return id;
	}

	public User getUser() {
		return user;
	}

	public NotificationType getType() {
		return type;
	}

	public String getTitle() {
		return title;
	}

	public String getMessage() {
		return message;
	}

	public String getReferenceType() {
		return referenceType;
	}

	public Long getReferenceId() {
		return referenceId;
	}

	public Instant getReadAt() {
		return readAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
