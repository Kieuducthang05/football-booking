package com.footballbooking.chat.websocket;

public record ChatPresencePayload(
		Long userId,
		boolean online) {
}
