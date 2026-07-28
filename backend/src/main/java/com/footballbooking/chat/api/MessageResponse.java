package com.footballbooking.chat.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.footballbooking.chat.domain.MessageStatus;
import com.footballbooking.chat.domain.MessageType;

public record MessageResponse(
		Long id,
		Long conversationId,
		Long senderId,
		UUID clientMessageId,
		MessageType type,
		String content,
		List<ChatAttachmentResponse> attachments,
		MessageStatus status,
		Instant editedAt,
		Instant createdAt,
		boolean mine) {

	public MessageResponse {
		attachments = List.copyOf(attachments);
	}
}
