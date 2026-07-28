package com.footballbooking.chat.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateDirectConversationRequest(
		@NotNull @Positive Long otherUserId,
		@Valid ChatContextRequest context) {
}
