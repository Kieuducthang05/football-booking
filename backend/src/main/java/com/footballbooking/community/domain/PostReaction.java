package com.footballbooking.community.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

@Entity
@Table(name = "community_post_reactions")
public class PostReaction {

	@EmbeddedId
	private PostReactionId id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private PostReactionType type;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected PostReaction() {
	}

	public PostReactionId getId() {
		return id;
	}

	public PostReactionType getType() {
		return type;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
