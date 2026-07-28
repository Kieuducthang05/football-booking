package com.footballbooking.chat.application.event;

public record ChatNotificationRequestedEvent(
		Long recipientId,
		Long conversationId,
		String senderName,
		String preview) {
}
