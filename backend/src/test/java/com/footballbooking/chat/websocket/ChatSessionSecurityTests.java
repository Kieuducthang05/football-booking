package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.ScheduledFuture;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

import com.footballbooking.config.security.DatabaseUserJwtAuthenticationConverter;

class ChatSessionSecurityTests {
	private final Instant now = Instant.parse("2026-10-08T00:00:00Z");
	private final DatabaseUserJwtAuthenticationConverter converter = mock(DatabaseUserJwtAuthenticationConverter.class);
	private final ThreadPoolTaskScheduler scheduler = mock(ThreadPoolTaskScheduler.class);
	private final ChatSessionSecurityService security = new ChatSessionSecurityService(converter, Clock.fixed(now, ZoneOffset.UTC), scheduler,
			new ChatTransportSecurityProperties(2000, 5, 120, Duration.ofSeconds(10), Duration.ofSeconds(10), 4));
	private final WebSocketSession session = mock(WebSocketSession.class);
	private final ScheduledFuture<?> future = mock(ScheduledFuture.class);

	private void register() throws Exception {
		when(session.getId()).thenReturn("session");
		when(session.isOpen()).thenReturn(true);
		doReturn(mock(ScheduledFuture.class), future).when(scheduler).schedule(any(Runnable.class), any(Instant.class));
		security.decorate(mock(WebSocketHandler.class)).afterConnectionEstablished(session);
	}

	@Test
	void storageFailureDropsOutboundPayloadAndClosesTransport() throws Exception {
		register();
		Jwt jwt = jwt(now.plusSeconds(60));
		security.bind("session", jwt);
		when(converter.convert(jwt)).thenThrow(new IllegalStateException("database unavailable"));
		var headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
		headers.setSessionId("session");
		var message = MessageBuilder.createMessage("private payload", headers.getMessageHeaders());
		assertThat(security.preSend(message, mock(org.springframework.messaging.MessageChannel.class))).isNull();
		verify(session).close(CloseStatus.POLICY_VIOLATION);
		verify(future).cancel(false);
		assertThat(security.authorize("session")).isFalse();
	}

	@Test
	void expiredTokenIsRejectedEvenWithinDecoderClockSkew() throws Exception {
		register();
		assertThatThrownBy(() -> security.bind("session", jwt(now.minusSeconds(1))))
				.isInstanceOf(BadCredentialsException.class);
		verifyNoInteractions(converter);
	}

	@Test
	void anonymousDeliveryHasNoAuthorizedSession() {
		assertThat(security.authorize("unknown")).isFalse();
		assertThat(security.authorize(null)).isFalse();
	}

	@Test
	void disconnectCancelsExpiryAndCannotAuthorizeAgain() throws Exception {
		register();
		security.bind("session", jwt(now.plusSeconds(60)));
		security.close("session");
		security.close("session");
		verify(session, times(1)).close(CloseStatus.POLICY_VIOLATION);
		verify(future).cancel(false);
		assertThat(security.authorize("session")).isFalse();
	}

	private Jwt jwt(Instant expires) {
		return Jwt.withTokenValue("test").header("alg", "HS256").subject("7")
				.issuedAt(now.minusSeconds(60)).expiresAt(expires).build();
	}
}
