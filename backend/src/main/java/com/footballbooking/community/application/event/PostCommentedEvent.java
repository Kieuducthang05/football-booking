package com.footballbooking.community.application.event;

public record PostCommentedEvent(
		Long actorId,
		String actorName,
		Long recipientId,
		Long postId,
		Long commentId) {
}
