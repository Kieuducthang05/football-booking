package com.footballbooking.chat.websocket;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ChatTypingRequest(
		@NotNull @Positive Long conversationId,
		boolean typing) {
}
