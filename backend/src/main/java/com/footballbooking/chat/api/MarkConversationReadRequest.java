package com.footballbooking.chat.api;

import jakarta.validation.constraints.Positive;

public record MarkConversationReadRequest(
		@Positive Long lastReadMessageId) {
}
