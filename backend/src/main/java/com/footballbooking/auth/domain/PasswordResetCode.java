package com.footballbooking.auth.domain;

import java.time.Instant;

import com.footballbooking.user.domain.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "password_reset_codes")
public class PasswordResetCode {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(name = "code_hash", nullable = false, length = 100)
	private String codeHash;

	@Column(name = "auth_version", nullable = false)
	private long authVersion;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(nullable = false)
	private int attempts;

	@Column(name = "max_attempts", nullable = false)
	private int maxAttempts;

	@Column(name = "used_at")
	private Instant usedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected PasswordResetCode() {
	}

	public PasswordResetCode(User user, String codeHash, Instant expiresAt, int maxAttempts) {
		this.user = user;
		this.authVersion = user.getAuthVersion();
		this.codeHash = codeHash;
		this.expiresAt = expiresAt;
		this.maxAttempts = maxAttempts;
	}

	@PrePersist
	void prePersist() {
		createdAt = Instant.now();
	}

	public boolean canBeUsed(Instant now) {
		return usedAt == null && expiresAt.isAfter(now) && attempts < maxAttempts
				&& authVersion == user.getAuthVersion();
	}

	public void recordFailedAttempt() {
		if (attempts < maxAttempts) {
			attempts++;
		}
	}

	public void markUsed(Instant now) {
		usedAt = now;
	}

	public User getUser() {
		return user;
	}

	public String getCodeHash() {
		return codeHash;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
