package com.footballbooking.auth.domain;

import java.time.Instant;
import java.util.UUID;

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
@Table(name = "refresh_tokens")
public class RefreshToken {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Column(name = "token_hash", nullable = false, unique = true, length = 64)
	private String tokenHash;

	@Column(name = "auth_version", nullable = false)
	private long authVersion;

	@Column(name = "family_id", nullable = false)
	private UUID familyId;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Column(name = "revoked_at")
	private Instant revokedAt;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "replaced_by_token_id")
	private RefreshToken replacedByToken;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "created_by_ip", length = 45)
	private String createdByIp;

	@Column(name = "user_agent", length = 255)
	private String userAgent;

	protected RefreshToken() {
	}

	public RefreshToken(
			User user,
			String tokenHash,
			UUID familyId,
			Instant expiresAt,
			String createdByIp,
			String userAgent) {
		this.user = user;
		this.authVersion = user.getAuthVersion();
		this.tokenHash = tokenHash;
		this.familyId = familyId;
		this.expiresAt = expiresAt;
		this.createdByIp = createdByIp;
		this.userAgent = userAgent;
	}

	@PrePersist
	void prePersist() {
		createdAt = Instant.now();
	}

	public boolean isExpired(Instant now) {
		return !expiresAt.isAfter(now);
	}

	public boolean isRevoked() {
		return revokedAt != null;
	}

	public boolean wasReplaced() {
		return replacedByToken != null;
	}

	public void revoke(Instant now) {
		if (revokedAt == null) {
			revokedAt = now;
		}
	}

	public void replaceWith(RefreshToken replacement, Instant now) {
		revoke(now);
		replacedByToken = replacement;
	}

	public Long getId() {
		return id;
	}

	public User getUser() {
		return user;
	}

	public long getAuthVersion() {
		return authVersion;
	}

	public UUID getFamilyId() {
		return familyId;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}
}
