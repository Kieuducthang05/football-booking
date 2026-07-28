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
@Table(name = "community_comments")
public class CommunityComment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "post_id", nullable = false)
	private CommunityPost post;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "author_id", nullable = false)
	private User author;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "parent_comment_id")
	private CommunityComment parentComment;

	@Column(nullable = false, length = 2000)
	private String body;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private CommunityContentStatus status;

	@Column(name = "reaction_count", nullable = false)
	private int reactionCount;

	@Column(name = "reply_count", nullable = false)
	private int replyCount;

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

	protected CommunityComment() {
	}

	private CommunityComment(
			CommunityPost post,
			User author,
			CommunityComment parentComment,
			String body) {
		this.post = post;
		this.author = author;
		this.parentComment = parentComment;
		this.body = body;
		this.status = CommunityContentStatus.ACTIVE;
	}

	public static CommunityComment create(CommunityPost post, User author, String body) {
		return new CommunityComment(post, author, null, body);
	}

	public static CommunityComment reply(
			CommunityPost post,
			User author,
			CommunityComment parentComment,
			String body) {
		return new CommunityComment(post, author, parentComment, body);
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
			throw new IllegalStateException("Only active comments can be hidden");
		}
		status = CommunityContentStatus.HIDDEN;
	}

	public void restore() {
		if (status != CommunityContentStatus.HIDDEN) {
			throw new IllegalStateException("Only hidden comments can be restored");
		}
		status = CommunityContentStatus.ACTIVE;
	}

	public boolean isReply() {
		return parentComment != null;
	}

	public Long getId() {
		return id;
	}

	public CommunityPost getPost() {
		return post;
	}

	public User getAuthor() {
		return author;
	}

	public CommunityComment getParentComment() {
		return parentComment;
	}

	public String getBody() {
		return body;
	}

	public CommunityContentStatus getStatus() {
		return status;
	}

	public int getReactionCount() {
		return reactionCount;
	}

	public int getReplyCount() {
		return replyCount;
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
