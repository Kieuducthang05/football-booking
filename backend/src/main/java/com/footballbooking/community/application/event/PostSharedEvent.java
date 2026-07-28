package com.footballbooking.community.application.event;

public record PostSharedEvent(
		Long actorId,
		String actorName,
		Long recipientId,
		Long postId,
		Long sharedPostId) {
}
