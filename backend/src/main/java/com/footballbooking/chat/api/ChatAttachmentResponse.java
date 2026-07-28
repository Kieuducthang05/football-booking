package com.footballbooking.chat.api;

public record ChatAttachmentResponse(
		Long id,
		String fileName,
		String contentType,
		long fileSize,
		String contentUrl) {
}
