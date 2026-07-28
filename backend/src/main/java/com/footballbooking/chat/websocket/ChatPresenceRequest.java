package com.footballbooking.chat.websocket;

import jakarta.validation.constraints.Positive;

public record ChatPresenceRequest(
		@Positive Long activeConversationId) {
}
