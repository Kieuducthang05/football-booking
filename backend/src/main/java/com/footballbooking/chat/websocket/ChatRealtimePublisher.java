package com.footballbooking.chat.websocket;

import java.time.Clock;
import java.util.UUID;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import com.footballbooking.chat.application.ChatMetrics;

@Component
public class ChatRealtimePublisher {

	public static final String CHAT_EVENTS_DESTINATION = "/queue/chat-events";

	private final SimpMessagingTemplate messagingTemplate;
	private final Clock clock;
	private final ChatMetrics chatMetrics;

	public ChatRealtimePublisher(
			SimpMessagingTemplate messagingTemplate,
			Clock clock,
			ChatMetrics chatMetrics) {
		this.messagingTemplate = messagingTemplate;
		this.clock = clock;
		this.chatMetrics = chatMetrics;
	}

	public void send(
			Long userId,
			String type,
			Long conversationId,
			Object payload) {
		try {
			messagingTemplate.convertAndSendToUser(
					userId.toString(),
					CHAT_EVENTS_DESTINATION,
					new ChatWebSocketEvent(
							UUID.randomUUID(),
							type,
							clock.instant(),
							conversationId,
							payload));
			chatMetrics.websocketDeliverySucceeded();
		}
		catch (RuntimeException exception) {
			chatMetrics.websocketDeliveryFailed();
			throw exception;
		}
	}
}
