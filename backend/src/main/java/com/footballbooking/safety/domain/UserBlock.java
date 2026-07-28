package com.footballbooking.safety.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "user_blocks")
public class UserBlock {

	@EmbeddedId
	private UserBlockId id;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected UserBlock() {
	}

	public UserBlockId getId() {
		return id;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
