package com.footballbooking.community.domain;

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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "community_posts")
public class CommunityPost {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "author_id", nullable = false)
	private User author;

	@Column(columnDefinition = "text")
	private String body;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private PostVisibility visibility;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private CommunityContentStatus status;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "shared_post_id")
	private CommunityPost sharedPost;

	@Column(name = "reaction_count", nullable = false)
	private int reactionCount;

	@Column(name = "comment_count", nullable = false)
	private int commentCount;

	@Column(name = "share_count", nullable = false)
	private int shareCount;

	@Column(name = "edited_at")
	private Instant editedAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@Column(name = "deleted_at")
	private Instant deletedAt;

	@Version
	@Column(nullable = false)
	private long version;

	protected CommunityPost() {
	}

	private CommunityPost(User author, String body, CommunityPost sharedPost) {
		this.author = author;
		this.body = body;
		this.visibility = PostVisibility.MEMBERS_ONLY;
		this.status = CommunityContentStatus.ACTIVE;
		this.sharedPost = sharedPost;
	}

	public static CommunityPost create(User author, String body) {
		return new CommunityPost(author, body, null);
	}

	public static CommunityPost share(User author, String body, CommunityPost originalPost) {
		return new CommunityPost(author, body, originalPost);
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

	public void updateBody(String body, Instant occurredAt) {
		this.body = body;
		this.editedAt = occurredAt;
	}

	public void delete(Instant occurredAt) {
		if (status == CommunityContentStatus.DELETED) {
			return;
		}
		status = CommunityContentStatus.DELETED;
		deletedAt = occurredAt;
	}

	public void hide() {
		if (status != CommunityContentStatus.ACTIVE) {
			throw new IllegalStateException("Only active posts can be hidden");
		}
		status = CommunityContentStatus.HIDDEN;
	}

	public void restore() {
		if (status != CommunityContentStatus.HIDDEN) {
			throw new IllegalStateException("Only hidden posts can be restored");
		}
		status = CommunityContentStatus.ACTIVE;
	}

	public Long getId() {
		return id;
	}

	public User getAuthor() {
		return author;
	}

	public String getBody() {
		return body;
	}

	public PostVisibility getVisibility() {
		return visibility;
	}

	public CommunityContentStatus getStatus() {
		return status;
	}

	public CommunityPost getSharedPost() {
		return sharedPost;
	}

	public int getReactionCount() {
		return reactionCount;
	}

	public int getCommentCount() {
		return commentCount;
	}

	public int getShareCount() {
		return shareCount;
	}

	public Instant getEditedAt() {
		return editedAt;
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
