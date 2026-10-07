package com.footballbooking.chat.websocket;

import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.footballbooking.config.security.DatabaseUserJwtAuthenticationConverter;

import jakarta.annotation.PreDestroy;

/** Checks each session, including outbound deliveries to subscriptions created earlier. */
@Component
public class ChatSessionSecurityService implements ChannelInterceptor {

	private static final Logger log = LoggerFactory.getLogger(ChatSessionSecurityService.class);
	private final ConcurrentHashMap<String, SessionState> sessions = new ConcurrentHashMap<>();
	private final DatabaseUserJwtAuthenticationConverter converter;
	private final Clock clock;
	private final ThreadPoolTaskScheduler scheduler;

	public ChatSessionSecurityService(DatabaseUserJwtAuthenticationConverter converter,
			Clock clock, ThreadPoolTaskScheduler chatBrokerTaskScheduler) {
		this.converter = converter;
		this.clock = clock;
		this.scheduler = chatBrokerTaskScheduler;
	}

	public WebSocketHandler decorate(WebSocketHandler handler) {
		return new WebSocketHandlerDecorator(handler) {
			@Override
			public void afterConnectionEstablished(WebSocketSession session) throws Exception {
				sessions.put(session.getId(), new SessionState(session));
				try {
					super.afterConnectionEstablished(session);
				}
				catch (Exception exception) {
					close(session.getId());
					throw exception;
				}
			}

			@Override
			public void afterConnectionClosed(WebSocketSession session, CloseStatus status) throws Exception {
				remove(session.getId());
				super.afterConnectionClosed(session, status);
			}
		};
	}

	public void bind(String sessionId, Jwt jwt) {
		SessionState state = sessionId == null ? null : sessions.get(sessionId);
		if (state == null || !state.session.isOpen()
				|| jwt.getExpiresAt() == null || !clock.instant().isBefore(jwt.getExpiresAt())) {
			throw new BadCredentialsException("WebSocket authentication is invalid");
		}
		synchronized (state) {
			if (sessions.get(sessionId) != state || !state.session.isOpen()) {
				throw new BadCredentialsException("WebSocket session is closed");
			}
			if (state.jwt != null) {
				throw new BadCredentialsException("WebSocket session is already authenticated");
			}
			state.jwt = jwt;
			state.expiryTask = scheduler.schedule(() -> close(sessionId), jwt.getExpiresAt());
		}
	}

	public boolean authorize(String sessionId) {
		SessionState state = sessionId == null ? null : sessions.get(sessionId);
		if (state == null) {
			return false;
		}
		try {
			Jwt jwt = state.jwt;
			if (jwt != null && state.session.isOpen() && clock.instant().isBefore(jwt.getExpiresAt())) {
				var authentication = converter.convert(jwt);
				if (authentication != null && authentication.isAuthenticated()) {
					return true;
				}
			}
		}
		catch (RuntimeException ignored) {
			// Fail closed for revoked accounts and unavailable authentication storage.
		}
		close(sessionId);
		return false;
	}

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		if (SimpMessageHeaderAccessor.getMessageType(message.getHeaders()) == SimpMessageType.MESSAGE
				&& !authorize(SimpMessageHeaderAccessor.getSessionId(message.getHeaders()))) {
			return null;
		}
		return message;
	}

	@EventListener
	public void disconnected(SessionDisconnectEvent event) {
		remove(event.getSessionId());
	}

	public void close(String sessionId) {
		SessionState state = remove(sessionId);
		if (state == null) {
			return;
		}
		try {
			state.session.close(CloseStatus.POLICY_VIOLATION);
		}
		catch (IOException | RuntimeException ignored) {
			log.warn("Failed to close revoked chat transport");
		}
	}

	private SessionState remove(String sessionId) {
		SessionState state = sessionId == null ? null : sessions.remove(sessionId);
		if (state != null) {
			synchronized (state) {
				if (state.expiryTask != null) {
					state.expiryTask.cancel(false);
				}
			}
		}
		return state;
	}

	@PreDestroy
	void shutdown() {
		for (String sessionId : sessions.keySet()) {
			close(sessionId);
		}
	}

	private static class SessionState {
		private final WebSocketSession session;
		private volatile Jwt jwt;
		private ScheduledFuture<?> expiryTask;
		private SessionState(WebSocketSession session) {
			this.session = session;
		}
	}
}
