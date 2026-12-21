package com.footballbooking.chat.application;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app.chat")
public record ChatProperties(
		int messageMaxLength,
		int maxAttachments,
		Duration editWindow,
		Duration typingExpiry,
		boolean presenceEnabled,
		WebSocket websocket) {

	public ChatProperties {
		if (messageMaxLength < 1 || messageMaxLength > 4000) {
			throw new IllegalStateException(
					"Chat message max length must be between 1 and 4000");
		}
		if (maxAttachments < 1 || maxAttachments > 5) {
			throw new IllegalStateException(
					"Chat maximum attachments must be between 1 and 5");
		}
		if (editWindow == null || editWindow.isNegative() || editWindow.isZero()) {
			throw new IllegalStateException("Chat edit window must be positive");
		}
		if (typingExpiry == null || typingExpiry.toMillis() < 1000) {
			throw new IllegalStateException("Chat typing expiry must be at least one second");
		}
		if (websocket == null) {
			throw new IllegalStateException("Chat WebSocket settings must be configured");
		}
	}

	public record WebSocket(
			List<String> allowedOrigins,
			Duration heartbeatSend,
			Duration heartbeatReceive,
			int messageSizeLimit,
			int sendBufferSizeLimit,
			Duration sendTimeLimit) {

		public WebSocket {
			if (allowedOrigins != null) {
				allowedOrigins = allowedOrigins.stream()
						.map(origin -> origin == null ? "" : origin.trim())
						.toList();
			}
			if (allowedOrigins == null || allowedOrigins.isEmpty()
					|| allowedOrigins.stream().anyMatch(
							origin -> origin == null || origin.isBlank() || "*".equals(origin))) {
				throw new IllegalStateException(
						"Chat WebSocket allowed origins must be explicit");
			}
			if (heartbeatSend == null || heartbeatSend.isNegative()
					|| heartbeatReceive == null || heartbeatReceive.isNegative()) {
				throw new IllegalStateException(
						"Chat WebSocket heartbeat durations must not be negative");
			}
			if (messageSizeLimit < 1024 || messageSizeLimit > 65_536
					|| sendBufferSizeLimit < messageSizeLimit
					|| sendBufferSizeLimit > 1_048_576
					|| sendTimeLimit == null
					|| sendTimeLimit.isNegative()
					|| sendTimeLimit.isZero()
					|| sendTimeLimit.toMillis() > Integer.MAX_VALUE) {
				throw new IllegalStateException(
						"Chat WebSocket transport limits are invalid");
			}
		}
	}
}
