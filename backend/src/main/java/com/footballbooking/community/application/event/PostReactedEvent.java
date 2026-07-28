package com.footballbooking.community.application.event;

import com.footballbooking.community.domain.PostReactionType;

public record PostReactedEvent(
		Long actorId,
		String actorName,
		Long recipientId,
		Long postId,
		PostReactionType reactionType) {
}
