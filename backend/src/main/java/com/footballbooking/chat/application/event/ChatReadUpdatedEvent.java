package com.footballbooking.chat.application.event;

public record ChatReadUpdatedEvent(
		Long conversationId,
		Long readerId,
		Long otherUserId) {
}
