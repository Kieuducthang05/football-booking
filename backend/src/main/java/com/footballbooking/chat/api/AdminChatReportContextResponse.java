package com.footballbooking.chat.api;

import java.util.List;

public record AdminChatReportContextResponse(
		Long reportId,
		Long conversationId,
		Long reportedMessageId,
		List<AdminChatContextMessageResponse> messages) {

	public AdminChatReportContextResponse {
		messages = List.copyOf(messages);
	}
}
