package com.footballbooking.community.application.event;

public record CommentRepliedEvent(
		Long actorId,
		String actorName,
		Long recipientId,
		Long postId,
		Long commentId) {
}
