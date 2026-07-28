package com.footballbooking.chat.api;

import java.time.Instant;

import com.footballbooking.chat.domain.MessageStatus;

public record LastMessageResponse(
		Long id,
		String preview,
		Long senderId,
		MessageStatus status,
		Instant createdAt) {
}
