package com.footballbooking.chat.api;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
		@NotNull UUID clientMessageId,
		@Size(max = 4000) String content,
		@Size(max = 5) List<Long> attachmentFileIds) {

	public SendMessageRequest {
		attachmentFileIds = attachmentFileIds == null
				? List.of()
				: List.copyOf(attachmentFileIds);
	}
}
