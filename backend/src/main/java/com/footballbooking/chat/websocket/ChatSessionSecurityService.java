package com.footballbooking.chat.websocket;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Semaphore;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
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
	private final ChatTransportSecurityProperties limits;
	private final Semaphore capacity;
	private final Map<String, Integer> userSessions = new HashMap<>();
	private static final CloseStatus OVERLOAD = new CloseStatus(1013, "Chat resource limit exceeded");

	public ChatSessionSecurityService(DatabaseUserJwtAuthenticationConverter converter,
			Clock clock, ThreadPoolTaskScheduler chatBrokerTaskScheduler,
			ChatTransportSecurityProperties limits) {
		this.converter = converter;
		this.clock = clock;
		this.scheduler = chatBrokerTaskScheduler;
		this.limits = limits;
		this.capacity = new Semaphore(limits.maxSessions());
	}

	public WebSocketHandler decorate(WebSocketHandler handler) {
		return new WebSocketHandlerDecorator(handler) {
			@Override
			public void afterConnectionEstablished(WebSocketSession session) throws Exception {
				if (!capacity.tryAcquire()) {
					session.close(OVERLOAD);
					return;
				}
				SessionState state = new SessionState(session, clock.instant().plus(limits.authenticationTimeout()));
				if (sessions.putIfAbsent(session.getId(), state) != null) {
					capacity.release();
					session.close(OVERLOAD);
					return;
				}
				try {
					synchronized (state) {
						state.expiryTask = scheduler.schedule(() -> {
							synchronized (state) {
								if (state.jwt == null) close(session.getId());
							}
						}, state.authenticationDeadline);
					}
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
			if (sessions.get(sessionId) != state || !state.session.isOpen()
					|| !clock.instant().isBefore(state.authenticationDeadline)) {
				throw new BadCredentialsException("WebSocket session is closed");
			}
			if (state.jwt != null) {
				throw new BadCredentialsException("WebSocket session is already authenticated");
			}
			boolean userAtCapacity;
			synchronized (userSessions) {
				int count = userSessions.getOrDefault(jwt.getSubject(), 0);
				userAtCapacity = count >= limits.maxSessionsPerUser();
				if (!userAtCapacity) {
					userSessions.put(jwt.getSubject(), count + 1);
				}
			}
			if (userAtCapacity) {
				// Socket I/O must not hold the shared lock for all accounts.
				close(sessionId, OVERLOAD);
				throw new BadCredentialsException("Chat connection limit exceeded");
			}
			state.jwt = jwt;
			if (state.expiryTask != null) state.expiryTask.cancel(false);
			state.expiryTask = scheduler.schedule(() -> close(sessionId), jwt.getExpiresAt());
		}
	}

	public boolean acceptInbound(StompHeaderAccessor headers) {
		String sessionId = headers.getSessionId();
		SessionState state = sessionId == null ? null : sessions.get(sessionId);
		if (state == null) return false;
		synchronized (state) {
			if (sessions.get(sessionId) != state || !state.session.isOpen()) return false;
			if (state.jwt == null && !clock.instant().isBefore(state.authenticationDeadline)) {
				close(sessionId);
				return false;
			}
			long now = clock.millis();
			if (now - state.windowStarted >= limits.frameWindow().toMillis()) {
				state.windowStarted = now;
				state.frames = 0;
			}
			if (++state.frames > limits.maxFrames()) {
				close(sessionId, OVERLOAD);
				return false;
			}
			StompCommand command = headers.getCommand();
			if (command == StompCommand.CONNECT) {
				if (state.connectReceived) {
					close(sessionId);
					return false;
				}
				state.connectReceived = true;
			}
			if (command == StompCommand.SUBSCRIBE) {
				String id = headers.getSubscriptionId();
				if (id == null || id.isBlank() || id.length() > 128
						|| state.subscriptionRegistrations >= limits.maxSubscriptions()
						|| !state.subscriptions.add(id)) {
					close(sessionId, OVERLOAD);
					return false;
				}
				state.subscriptionRegistrations++;
			} else if (command == StompCommand.UNSUBSCRIBE) {
				state.subscriptions.remove(headers.getSubscriptionId());
			}
			return true;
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
		close(sessionId, CloseStatus.POLICY_VIOLATION);
	}

	private void close(String sessionId, CloseStatus status) {
		SessionState state = remove(sessionId);
		if (state == null) {
			return;
		}
		try {
			state.session.close(status);
		}
		catch (IOException | RuntimeException ignored) {
			log.warn("Failed to close chat transport");
		}
	}

	private SessionState remove(String sessionId) {
		SessionState state = sessionId == null ? null : sessions.remove(sessionId);
		if (state != null) {
			capacity.release();
			synchronized (state) {
				if (state.expiryTask != null) {
					state.expiryTask.cancel(false);
				}
				if (state.jwt != null) {
					synchronized (userSessions) {
						userSessions.computeIfPresent(state.jwt.getSubject(), (user, count) -> count <= 1 ? null : count - 1);
					}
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
		private final Instant authenticationDeadline;
		private final Set<String> subscriptions = new HashSet<>();
		// Lifetime budget: UNSUBSCRIBE must not let queued, concurrently handled
		// frames create more broker subscriptions than the admission limit.
		private int subscriptionRegistrations;
		private boolean connectReceived;
		private long windowStarted;
		private int frames;
		private SessionState(WebSocketSession session, Instant authenticationDeadline) {
			this.session = session;
			this.authenticationDeadline = authenticationDeadline;
		}
	}
}
