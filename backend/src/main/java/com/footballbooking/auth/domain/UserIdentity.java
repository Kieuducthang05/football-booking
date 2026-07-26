package com.footballbooking.auth.domain;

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
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
		name = "user_identities",
		uniqueConstraints = {
				@UniqueConstraint(
						name = "uk_user_identities_provider_subject",
						columnNames = {"provider", "provider_subject"}),
				@UniqueConstraint(
						name = "uk_user_identities_user_provider",
						columnNames = {"user_id", "provider"})
		})
public class UserIdentity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private IdentityProvider provider;

	@Column(name = "provider_subject", nullable = false, length = 255)
	private String providerSubject;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected UserIdentity() {
	}

	public UserIdentity(User user, IdentityProvider provider, String providerSubject) {
		this.user = user;
		this.provider = provider;
		this.providerSubject = providerSubject;
	}

	@PrePersist
	void prePersist() {
		createdAt = Instant.now();
	}

	public User getUser() {
		return user;
	}
}
