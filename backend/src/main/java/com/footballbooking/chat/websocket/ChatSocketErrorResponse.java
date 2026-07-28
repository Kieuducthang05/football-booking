package com.footballbooking.chat.websocket;

public record ChatSocketErrorResponse(
		String code,
		String message) {
}
