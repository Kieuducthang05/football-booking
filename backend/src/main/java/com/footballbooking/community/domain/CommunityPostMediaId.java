package com.footballbooking.community.domain;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class CommunityPostMediaId implements Serializable {

	@Column(name = "post_id")
	private Long postId;

	@Column(name = "file_id")
	private Long fileId;

	protected CommunityPostMediaId() {
	}

	public CommunityPostMediaId(Long postId, Long fileId) {
		this.postId = postId;
		this.fileId = fileId;
	}

	public Long getPostId() {
		return postId;
	}

	public Long getFileId() {
		return fileId;
	}

	@Override
	public boolean equals(Object other) {
		if (this == other) return true;
		if (!(other instanceof CommunityPostMediaId that)) return false;
		return Objects.equals(postId, that.postId) && Objects.equals(fileId, that.fileId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(postId, fileId);
	}
}
