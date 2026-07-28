package com.footballbooking.chat.application.event;

public record ChatMessageCreatedEvent(
		Long conversationId,
		Long messageId,
		Long senderId,
		Long recipientId,
		String preview) {
}
