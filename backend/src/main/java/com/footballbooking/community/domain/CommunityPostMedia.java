package com.footballbooking.community.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

@Entity
@Table(name = "community_post_media")
public class CommunityPostMedia {

	@EmbeddedId
	private CommunityPostMediaId id;

	@MapsId("postId")
	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "post_id", nullable = false)
	private CommunityPost post;

	@Column(nullable = false)
	private short position;

	protected CommunityPostMedia() {
	}

	private CommunityPostMedia(CommunityPost post, Long fileId, short position) {
		this.id = new CommunityPostMediaId(post.getId(), fileId);
		this.post = post;
		this.position = position;
	}

	public static CommunityPostMedia attach(CommunityPost post, Long fileId, int position) {
		return new CommunityPostMedia(post, fileId, (short) position);
	}

	public Long getPostId() {
		return id.getPostId();
	}

	public Long getFileId() {
		return id.getFileId();
	}

	public short getPosition() {
		return position;
	}
}
