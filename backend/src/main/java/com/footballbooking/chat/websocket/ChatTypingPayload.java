package com.footballbooking.chat.websocket;

import java.time.Instant;

public record ChatTypingPayload(
		Long conversationId,
		Long userId,
		boolean typing,
		Instant expiresAt) {
}
