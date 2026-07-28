package com.footballbooking.chat.application.event;

public record ChatMessageUpdatedEvent(
		Long conversationId,
		Long messageId,
		Long firstUserId,
		Long secondUserId,
		boolean deleted) {
}
