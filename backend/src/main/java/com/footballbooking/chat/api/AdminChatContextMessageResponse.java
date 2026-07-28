package com.footballbooking.chat.api;

import java.time.Instant;

import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.domain.MessageType;

public record AdminChatContextMessageResponse(
		Long id,
		Long senderId,
		String senderName,
		MessageType type,
		String content,
		MessageStatus status,
		Instant editedAt,
		Instant createdAt,
		boolean reported) {
}
