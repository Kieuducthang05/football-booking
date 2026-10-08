package com.footballbooking.chat.websocket;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

/** Bounds work before JWT decoding, account lookups, and broker subscription fan-out. */
@Component
public class ChatInboundTrafficInterceptor implements ChannelInterceptor {
	private final ChatSessionSecurityService sessions;

	public ChatInboundTrafficInterceptor(ChatSessionSecurityService sessions) {
		this.sessions = sessions;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor headers = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
		if (headers != null && headers.getCommand() == StompCommand.DISCONNECT) return message;
		if (headers == null || !sessions.acceptInbound(headers)) {
			// Do not attach the rejected frame: CONNECT may contain a bearer token.
			throw new MessageDeliveryException("WebSocket traffic or session limit exceeded");
		}
		return message;
	}
}
