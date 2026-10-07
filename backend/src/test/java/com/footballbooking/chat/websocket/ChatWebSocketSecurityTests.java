package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import com.footballbooking.config.security.DatabaseUserJwtAuthenticationConverter;

class ChatWebSocketSecurityTests {

	@Test
	void connectBearerTokenBecomesTheStompPrincipal() {
		JwtDecoder decoder = org.mockito.Mockito.mock(JwtDecoder.class);
		DatabaseUserJwtAuthenticationConverter converter =
				org.mockito.Mockito.mock(DatabaseUserJwtAuthenticationConverter.class);
		Jwt jwt = new Jwt(
				"token",
				Instant.now(),
				Instant.now().plusSeconds(60),
				Map.of("alg", "HS256"),
				Map.of("sub", "42"));
		var authentication = UsernamePasswordAuthenticationToken.authenticated(
				"42",
				"token",
				List.of());
		when(decoder.decode("valid-token")).thenReturn(jwt);
		when(converter.convert(jwt)).thenReturn(authentication);
		JwtStompAuthenticationInterceptor interceptor =
				new JwtStompAuthenticationInterceptor(decoder, converter,
						org.mockito.Mockito.mock(ChatSessionSecurityService.class));
		Message<byte[]> message = stompMessage(
				StompCommand.CONNECT,
				null,
				null,
				"Bearer valid-token");

		Message<?> authenticated = interceptor.preSend(message, ignoredChannel());
		StompHeaderAccessor headers = StompHeaderAccessor.wrap(authenticated);

		assertThat(headers.getUser()).isNotNull();
		assertThat(headers.getUser().getName()).isEqualTo("42");
	}

	@Test
	void missingConnectTokenIsRejected() {
		JwtStompAuthenticationInterceptor interceptor =
				new JwtStompAuthenticationInterceptor(
						org.mockito.Mockito.mock(JwtDecoder.class),
						org.mockito.Mockito.mock(DatabaseUserJwtAuthenticationConverter.class),
						org.mockito.Mockito.mock(ChatSessionSecurityService.class));

		assertThatThrownBy(() -> interceptor.preSend(
				stompMessage(StompCommand.CONNECT, null, null, null),
				ignoredChannel()))
				.isInstanceOf(MessageDeliveryException.class);
	}

	@Test
	void invalidConnectTokenIsNotRetainedInTheFailure() {
		JwtDecoder decoder = org.mockito.Mockito.mock(JwtDecoder.class);
		DatabaseUserJwtAuthenticationConverter converter =
				org.mockito.Mockito.mock(DatabaseUserJwtAuthenticationConverter.class);
		JwtStompAuthenticationInterceptor interceptor =
				new JwtStompAuthenticationInterceptor(decoder, converter,
						org.mockito.Mockito.mock(ChatSessionSecurityService.class));
		String secretToken = "super-secret-token-value";
		when(decoder.decode(secretToken))
				.thenThrow(new IllegalArgumentException("JWT signature is invalid"));

		MessageDeliveryException exception = catchThrowableOfType(
				() -> interceptor.preSend(
						stompMessage(
								StompCommand.CONNECT,
								null,
								null,
								"Bearer " + secretToken),
						ignoredChannel()),
				MessageDeliveryException.class);

		assertThat(exception.getFailedMessage()).isNull();
		assertThat(exception.toString())
				.doesNotContain(secretToken)
				.doesNotContain("Authorization");
	}

	@Test
	void heartbeatFramesAreAllowedThroughTheInboundChannel() {
		ChatMessageAuthorizationInterceptor interceptor =
				new ChatMessageAuthorizationInterceptor();
		SimpMessageHeaderAccessor accessor =
				SimpMessageHeaderAccessor.create(SimpMessageType.HEARTBEAT);
		accessor.setLeaveMutable(true);
		Message<byte[]> heartbeat = MessageBuilder.createMessage(
				new byte[0],
				accessor.getMessageHeaders());

		assertThat(interceptor.preSend(heartbeat, ignoredChannel()))
				.isSameAs(heartbeat);
	}

	@Test
	void onlyExactUserQueuesAndApplicationDestinationsAreAllowed() {
		ChatMessageAuthorizationInterceptor interceptor =
				new ChatMessageAuthorizationInterceptor();
		var principal = UsernamePasswordAuthenticationToken.authenticated(
				"42",
				"token",
				List.of());

		assertThat(interceptor.preSend(
				stompMessage(
						StompCommand.SUBSCRIBE,
						"/user/queue/chat-events",
						principal,
						null),
				ignoredChannel()))
				.isNotNull();
		assertThat(interceptor.preSend(
				stompMessage(
						StompCommand.SEND,
						"/app/chat.typing",
						principal,
						null),
				ignoredChannel()))
				.isNotNull();

		assertThatThrownBy(() -> interceptor.preSend(
				stompMessage(
						StompCommand.SUBSCRIBE,
						"/user/queue/*",
						principal,
						null),
				ignoredChannel()))
				.isInstanceOf(AccessDeniedException.class);
		assertThatThrownBy(() -> interceptor.preSend(
				stompMessage(
						StompCommand.SEND,
						"/topic/conversations/1",
						principal,
						null),
				ignoredChannel()))
				.isInstanceOf(AccessDeniedException.class);
		assertThatThrownBy(() -> interceptor.preSend(
				stompMessage(
						StompCommand.SUBSCRIBE,
						"/user/queue/chat-events",
						null,
						null),
				ignoredChannel()))
				.isInstanceOf(AccessDeniedException.class);
	}

	private Message<byte[]> stompMessage(
			StompCommand command,
			String destination,
			java.security.Principal principal,
			String authorization) {
		StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
		accessor.setSessionId("test-session");
		if (destination != null) {
			accessor.setDestination(destination);
		}
		if (principal != null) {
			accessor.setUser(principal);
		}
		if (authorization != null) {
			accessor.setNativeHeader("Authorization", authorization);
		}
		accessor.setLeaveMutable(true);
		return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
	}

	private org.springframework.messaging.MessageChannel ignoredChannel() {
		return org.mockito.Mockito.mock(org.springframework.messaging.MessageChannel.class);
	}
}
