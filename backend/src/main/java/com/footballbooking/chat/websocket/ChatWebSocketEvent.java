package com.footballbooking.chat.websocket;

import java.time.Instant;
import java.util.UUID;

public record ChatWebSocketEvent(
		UUID eventId,
		String type,
		Instant occurredAt,
		Long conversationId,
		Object payload) {
}
