package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

import com.footballbooking.config.security.DatabaseUserJwtAuthenticationConverter;

class ChatTransportLimitsTests {
	private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-10-08T00:00:00Z"));
	private final Clock clock = mock(Clock.class);
	private final DatabaseUserJwtAuthenticationConverter converter = mock(DatabaseUserJwtAuthenticationConverter.class);
	private final ThreadPoolTaskScheduler scheduler = mock(ThreadPoolTaskScheduler.class);
	private final List<Task> tasks = Collections.synchronizedList(new ArrayList<>());
	private ChatSessionSecurityService security;
	private WebSocketHandler handler;

	@BeforeEach
	void setup() {
		when(clock.instant()).thenAnswer(ignored -> now.get());
		when(clock.millis()).thenAnswer(ignored -> now.get().toEpochMilli());
		doAnswer(invocation -> {
			ScheduledFuture<?> future = mock(ScheduledFuture.class);
			tasks.add(new Task(invocation.getArgument(0), invocation.getArgument(1), future));
			return future;
		}).when(scheduler).schedule(any(Runnable.class), any(Instant.class));
		configure(10, 2, 3, 2);
	}

	private void configure(int sessions, int perUser, int frames, int subscriptions) {
		security = new ChatSessionSecurityService(converter, clock, scheduler,
				new ChatTransportSecurityProperties(sessions, perUser, frames, Duration.ofSeconds(10), Duration.ofSeconds(10), subscriptions));
		handler = security.decorate(mock(WebSocketHandler.class));
	}

	private WebSocketSession register(String id) throws Exception {
		WebSocketSession session = mock(WebSocketSession.class);
		AtomicBoolean open = new AtomicBoolean(true);
		when(session.getId()).thenReturn(id);
		when(session.isOpen()).thenAnswer(ignored -> open.get());
		doAnswer(ignored -> { open.set(false); return null; }).when(session).close(any(CloseStatus.class));
		handler.afterConnectionEstablished(session);
		return session;
	}

	private Jwt jwt(String subject) {
		return Jwt.withTokenValue("secret-test-token").header("alg", "HS256").subject(subject)
				.issuedAt(now.get()).expiresAt(now.get().plusSeconds(60)).build();
	}

	private StompHeaderAccessor frame(String session, StompCommand command, String subscription) {
		var headers = command == null ? StompHeaderAccessor.createForHeartbeat() : StompHeaderAccessor.create(command);
		headers.setSessionId(session);
		if (subscription != null) headers.setSubscriptionId(subscription);
		return headers;
	}

	@Test
	void floodIsRejectedBeforeDatabaseLookupIncludingHeartbeats() throws Exception {
		var session = register("flood");
		for (int i = 0; i < 3; i++) assertThat(security.acceptInbound(frame("flood", null, null))).isTrue();
		assertThat(security.acceptInbound(frame("flood", StompCommand.SEND, null))).isFalse();
		verify(session).close(argThat(status -> status.getCode() == 1013));
		verifyNoInteractions(converter);
	}

	@Test
	void frameWindowRecoversForAnOtherwiseValidSession() throws Exception {
		register("normal");
		security.bind("normal", jwt("7"));
		for (int i = 0; i < 3; i++) assertThat(security.acceptInbound(frame("normal", StompCommand.SEND, null))).isTrue();
		now.set(now.get().plusSeconds(10));
		assertThat(security.acceptInbound(frame("normal", StompCommand.SEND, null))).isTrue();
	}

	@Test
	void duplicateConnectIsRejectedBeforeAnotherTokenDecodeAndDoesNotExposeFrame() throws Exception {
		register("connect");
		var traffic = new ChatInboundTrafficInterceptor(security);
		var headers = frame("connect", StompCommand.CONNECT, null);
		headers.setNativeHeader("Authorization", "Bearer secret-test-token");
		headers.setLeaveMutable(true);
		var message = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
		assertThat(traffic.preSend(message, null)).isSameAs(message);
		var failure = catchThrowableOfType(() -> traffic.preSend(message, null), MessageDeliveryException.class);
		assertThat(failure.getFailedMessage()).isNull();
		assertThat(failure.toString()).doesNotContain("secret-test-token", "Authorization");
		verifyNoInteractions(converter);
	}

	@Test
	void inboundChainRejectsFloodBeforeAuthenticationDatabaseReads() throws Exception {
		var session = register("chain");
		Jwt token = jwt("7");
		security.bind("chain", token);
		when(converter.convert(token)).thenReturn(UsernamePasswordAuthenticationToken.authenticated("7", null, List.of()));
		var channel = new ExecutorSubscribableChannel();
		channel.setInterceptors(List.of(new ChatInboundTrafficInterceptor(security),
				new JwtStompAuthenticationInterceptor(mock(JwtDecoder.class), converter, security),
				new ChatMessageAuthorizationInterceptor()));
		var headers = frame("chain", StompCommand.SEND, null);
		headers.setDestination("/app/chat.presence");
		headers.setUser(UsernamePasswordAuthenticationToken.authenticated("7", null, List.of()));
		headers.setLeaveMutable(true);
		var message = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
		for (int i = 0; i < 3; i++) channel.send(message);
		assertThatThrownBy(() -> channel.send(message)).isInstanceOf(MessageDeliveryException.class);
		verify(converter, times(3)).convert(token);
		verify(session).close(argThat(status -> status.getCode() == 1013));
	}

	@Test
	void unsubscribeCannotResetSubscriptionAdmissionBudget() throws Exception {
		configure(10, 2, 120, 2);
		var session = register("subs");
		assertThat(security.acceptInbound(frame("subs", StompCommand.SUBSCRIBE, "a"))).isTrue();
		assertThat(security.acceptInbound(frame("subs", StompCommand.SUBSCRIBE, "b"))).isTrue();
		assertThat(security.acceptInbound(frame("subs", StompCommand.UNSUBSCRIBE, "a"))).isTrue();
		assertThat(security.acceptInbound(frame("subs", StompCommand.SUBSCRIBE, "c"))).isFalse();
		verify(session).close(argThat(status -> status.getCode() == 1013));
	}

	@Test
	void duplicateAndOversizedSubscriptionIdsAreRejected() throws Exception {
		register("duplicate");
		assertThat(security.acceptInbound(frame("duplicate", StompCommand.SUBSCRIBE, "same"))).isTrue();
		assertThat(security.acceptInbound(frame("duplicate", StompCommand.SUBSCRIBE, "same"))).isFalse();
		register("oversized");
		assertThat(security.acceptInbound(frame("oversized", StompCommand.SUBSCRIBE, "a".repeat(129)))).isFalse();
	}

	@Test
	void anonymousSessionTimesOutAndAuthenticatedSessionIgnoresCanceledTimeout() throws Exception {
		var anonymous = register("anonymous");
		Task anonymousDeadline = tasks.getFirst();
		assertThat(anonymousDeadline.at()).isEqualTo(now.get().plusSeconds(10));
		anonymousDeadline.action().run();
		verify(anonymous).close(CloseStatus.POLICY_VIOLATION);
		var authenticated = register("authenticated");
		Task canceledDeadline = tasks.getLast();
		security.bind("authenticated", jwt("7"));
		verify(canceledDeadline.future()).cancel(false);
		canceledDeadline.action().run();
		verify(authenticated, never()).close(any());
	}

	@Test
	void delayedSchedulerCannotExtendAuthenticationDeadline() throws Exception {
		register("late");
		now.set(now.get().plusSeconds(10));
		assertThatThrownBy(() -> security.bind("late", jwt("7"))).isInstanceOf(BadCredentialsException.class);
		assertThat(security.acceptInbound(frame("late", StompCommand.CONNECT, null))).isFalse();
	}

	@Test
	void userConnectionSlotsAreReleasedExactlyOnce() throws Exception {
		configure(10, 1, 120, 2);
		register("first");
		security.bind("first", jwt("7"));
		var rejected = register("second");
		assertThatThrownBy(() -> security.bind("second", jwt("7"))).isInstanceOf(BadCredentialsException.class);
		verify(rejected).close(argThat(status -> status.getCode() == 1013));
		security.close("first");
		security.close("first");
		register("third");
		security.bind("third", jwt("7"));
		register("other-user");
		security.bind("other-user", jwt("8"));
	}

	@Test
	void globalCapacityIsAtomicAndRejectedConnectionsDoNotAllocateTimers() throws Exception {
		configure(2, 1, 120, 2);
		List<WebSocketSession> sockets = Collections.synchronizedList(new ArrayList<>());
		try (var executor = Executors.newFixedThreadPool(8)) {
			List<java.util.concurrent.Future<?>> futures = new ArrayList<>();
			for (int i = 0; i < 24; i++) {
				String id = "session-" + i;
				futures.add(executor.submit(() -> { try { sockets.add(register(id)); } catch (Exception e) { throw new RuntimeException(e); } }));
			}
			for (var future : futures) future.get();
		}
		assertThat(sockets.stream().filter(WebSocketSession::isOpen).count()).isEqualTo(2);
		assertThat(tasks).hasSize(2);
		for (var socket : sockets) security.close(socket.getId());
		assertThat(register("after-cleanup").isOpen()).isTrue();
	}

	@Test
	void slowCloseOfOverLimitUserDoesNotBlockOtherAccounts() throws Exception {
		configure(10, 1, 120, 2);
		register("first");
		security.bind("first", jwt("7"));
		var rejected = register("over-limit");
		register("other");
		CountDownLatch closing = new CountDownLatch(1);
		CountDownLatch releaseClose = new CountDownLatch(1);
		doAnswer(ignored -> { closing.countDown(); releaseClose.await(5, TimeUnit.SECONDS); return null; })
				.when(rejected).close(any(CloseStatus.class));
		try (var executor = Executors.newFixedThreadPool(2)) {
			try {
				var denial = executor.submit(() -> assertThatThrownBy(() -> security.bind("over-limit", jwt("7")))
						.isInstanceOf(BadCredentialsException.class));
				assertThat(closing.await(2, TimeUnit.SECONDS)).isTrue();
				executor.submit(() -> security.bind("other", jwt("8"))).get(2, TimeUnit.SECONDS);
				releaseClose.countDown();
				denial.get(2, TimeUnit.SECONDS);
			} finally {
				releaseClose.countDown();
			}
		}
	}

	@Test
	void disconnectRemainsAllowedAfterSessionRemoval() {
		var headers = frame("gone", StompCommand.DISCONNECT, null);
		headers.setLeaveMutable(true);
		var message = MessageBuilder.createMessage(new byte[0], headers.getMessageHeaders());
		assertThat(new ChatInboundTrafficInterceptor(security).preSend(message, null)).isSameAs(message);
	}

	@Test
	void failedTransportInitializationReleasesCapacity() throws Exception {
		configure(1, 1, 120, 2);
		var failingHandler = mock(WebSocketHandler.class);
		doThrow(new IllegalStateException("initialization failed")).when(failingHandler).afterConnectionEstablished(any());
		handler = security.decorate(failingHandler);
		assertThatThrownBy(() -> register("failed")).isInstanceOf(IllegalStateException.class);
		handler = security.decorate(mock(WebSocketHandler.class));
		assertThat(register("replacement").isOpen()).isTrue();
	}

	@Test
	void configurationBindsSafeDefaultsAndRejectsInvalidLimits() {
		new ApplicationContextRunner().withUserConfiguration(PropertiesConfiguration.class).run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBean(ChatTransportSecurityProperties.class).maxSessions()).isEqualTo(2000);
			assertThat(context.getBean(ChatTransportSecurityProperties.class).authenticationTimeout()).isEqualTo(Duration.ofSeconds(10));
		});
		new ApplicationContextRunner().withUserConfiguration(PropertiesConfiguration.class)
				.withPropertyValues("app.chat.websocket.security.max-frames=0")
				.run(context -> assertThat(context).hasFailed());
	}

	@Configuration
	@EnableConfigurationProperties(ChatTransportSecurityProperties.class)
	static class PropertiesConfiguration {}
	private record Task(Runnable action, Instant at, ScheduledFuture<?> future) {}
}
