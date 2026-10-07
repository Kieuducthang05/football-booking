package com.footballbooking.user.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "users")
public class User {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 254)
	private String email;

	@Column(length = 20)
	private String phone;

	@Column(name = "password_hash", nullable = false, length = 100)
	private String passwordHash;

	@Column(name = "auth_version", nullable = false)
	private long authVersion;

	@Column(name = "full_name", nullable = false, length = 100)
	private String fullName;

	@Column(name = "avatar_url", length = 2048)
	private String avatarUrl;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UserRole role;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private UserStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected User() {
	}

	private User(String email, String phone, String passwordHash, String fullName) {
		this.email = email;
		this.phone = phone;
		this.passwordHash = passwordHash;
		this.fullName = fullName;
		this.role = UserRole.CUSTOMER;
		this.status = UserStatus.ACTIVE;
	}

	public static User createCustomer(String email, String phone, String passwordHash, String fullName) {
		return new User(email, phone, passwordHash, fullName);
	}

	@PrePersist
	void prePersist() {
		Instant now = Instant.now();
		createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void preUpdate() {
		updatedAt = Instant.now();
	}

	public void changeRole(UserRole role) {
		if (this.role != role) {
			authVersion = Math.incrementExact(authVersion);
		}
		this.role = role;
	}

	public void block() {
		if (status != UserStatus.BLOCKED) {
			authVersion = Math.incrementExact(authVersion);
		}
		status = UserStatus.BLOCKED;
	}

	public void activate() {
		status = UserStatus.ACTIVE;
	}

	public void softDelete(Instant deletedAt) {
		if (status != UserStatus.DELETED) {
			authVersion = Math.incrementExact(authVersion);
		}
		status = UserStatus.DELETED;
		this.deletedAt = deletedAt;
	}

	public void updateProfile(String fullName, String phone, String avatarUrl) {
		this.fullName = fullName;
		this.phone = phone;
		this.avatarUrl = avatarUrl;
	}

	public void changePassword(String passwordHash) {
		authVersion = Math.incrementExact(authVersion);
		this.passwordHash = passwordHash;
	}

	public long getAuthVersion() {
		return authVersion;
	}

	public boolean isActive() {
		return status == UserStatus.ACTIVE;
	}

	public Long getId() {
		return id;
	}

	public String getEmail() {
		return email;
	}

	public String getPhone() {
		return phone;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public String getFullName() {
		return fullName;
	}

	public String getAvatarUrl() {
		return avatarUrl;
	}

	public UserRole getRole() {
		return role;
	}

	public UserStatus getStatus() {
		return status;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}

	public Instant getDeletedAt() {
		return deletedAt;
	}
}
