package com.footballbooking.chat.websocket;

import java.security.Principal;
import java.util.Set;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

@Component
public class ChatMessageAuthorizationInterceptor implements ChannelInterceptor {

	private static final Set<String> ALLOWED_SUBSCRIPTIONS = Set.of(
			"/user/queue/chat-events",
			"/user/queue/chat-errors");
	private static final Set<String> ALLOWED_SEND_DESTINATIONS = Set.of(
			"/app/chat.typing",
			"/app/chat.presence");

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders())
				== SimpMessageType.HEARTBEAT) {
			return message;
		}
		StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(
				message,
				StompHeaderAccessor.class);
		if (accessor == null || accessor.getCommand() == null) {
			throw new AccessDeniedException("Unsupported STOMP frame");
		}
		StompCommand command = accessor.getCommand();
		if (command == StompCommand.CONNECT) {
			requireAuthenticated(accessor.getUser());
			return message;
		}
		if (command == StompCommand.DISCONNECT) {
			return message;
		}
		requireAuthenticated(accessor.getUser());
		if (command == StompCommand.SUBSCRIBE) {
			requireAllowed(accessor.getDestination(), ALLOWED_SUBSCRIPTIONS);
		}
		else if (command == StompCommand.SEND) {
			requireAllowed(accessor.getDestination(), ALLOWED_SEND_DESTINATIONS);
		}
		else if (command != StompCommand.UNSUBSCRIBE
				&& command != StompCommand.ACK
				&& command != StompCommand.NACK) {
			throw new AccessDeniedException("STOMP command is not allowed");
		}
		return message;
	}

	private void requireAuthenticated(Principal principal) {
		if (principal == null || principal.getName() == null
				|| principal.getName().isBlank()) {
			throw new AccessDeniedException("WebSocket authentication is required");
		}
	}

	private void requireAllowed(String destination, Set<String> allowed) {
		if (destination == null || !allowed.contains(destination)) {
			throw new AccessDeniedException("STOMP destination is not allowed");
		}
	}
}
