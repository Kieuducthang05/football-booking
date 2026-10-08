package com.footballbooking.chat.websocket;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

import com.footballbooking.config.security.DatabaseUserJwtAuthenticationConverter;

@Component
public class JwtStompAuthenticationInterceptor implements ChannelInterceptor {

	private static final String BEARER_PREFIX = "Bearer ";

	private final JwtDecoder jwtDecoder;
	private final DatabaseUserJwtAuthenticationConverter authenticationConverter;
	private final ChatSessionSecurityService sessionSecurity;

	public JwtStompAuthenticationInterceptor(
			JwtDecoder jwtDecoder,
			DatabaseUserJwtAuthenticationConverter authenticationConverter,
			ChatSessionSecurityService sessionSecurity) {
		this.jwtDecoder = jwtDecoder;
		this.authenticationConverter = authenticationConverter;
		this.sessionSecurity = sessionSecurity;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(
				message,
				StompHeaderAccessor.class);
		if (accessor == null) {
			return message;
		}
		if (accessor.getCommand() != StompCommand.CONNECT) {
			if (accessor.getCommand() != null && accessor.getCommand() != StompCommand.DISCONNECT
					&& !sessionSecurity.authorize(accessor.getSessionId())) {
				throw new MessageDeliveryException("WebSocket authentication is no longer valid");
			}
			return message;
		}
		String authorization = accessor.getFirstNativeHeader("Authorization");
		if (authorization == null || !authorization.startsWith(BEARER_PREFIX)
				|| authorization.length() == BEARER_PREFIX.length()) {
			sessionSecurity.close(accessor.getSessionId());
			throw new MessageDeliveryException(
					"STOMP CONNECT requires a Bearer access token");
		}
		try {
			Jwt jwt = jwtDecoder.decode(authorization.substring(BEARER_PREFIX.length()));
			AbstractAuthenticationToken authentication =
					authenticationConverter.convert(jwt);
			if (authentication == null || !authentication.isAuthenticated()) {
				throw new BadCredentialsException("WebSocket authentication failed");
			}
			sessionSecurity.bind(accessor.getSessionId(), jwt);
			accessor.setUser(authentication);
			return message;
		}
		catch (RuntimeException ignored) {
			sessionSecurity.close(accessor.getSessionId());
			throw new MessageDeliveryException(
					"WebSocket access token is invalid");
		}
	}
}
