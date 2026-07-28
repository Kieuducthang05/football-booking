package com.footballbooking.chat.api;

import java.time.Instant;

public record ReadStateResponse(
		Long conversationId,
		Long userId,
		Long lastReadMessageId,
		int unreadCount,
		Instant readAt) {
}
