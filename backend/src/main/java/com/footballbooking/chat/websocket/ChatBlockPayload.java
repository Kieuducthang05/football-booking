package com.footballbooking.chat.websocket;

public record ChatBlockPayload(
		Long conversationId,
		Long blockerId,
		Long blockedUserId,
		boolean blocked) {
}
