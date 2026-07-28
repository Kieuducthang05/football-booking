package com.footballbooking.community.api;

import java.time.Instant;

import com.footballbooking.community.domain.CommunityContentStatus;

public record CommentResponse(
		Long id,
		Long postId,
		Long parentCommentId,
		CommunityAuthorResponse author,
		String body,
		CommunityContentStatus status,
		int replyCount,
		Instant createdAt,
		Instant editedAt,
		CommentPermissionsResponse permissions) {
}
