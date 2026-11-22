package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Type;
import java.net.URI;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.websocket.server.WsSci;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.MapPropertySource;
import org.springframework.messaging.converter.SimpleMessageConverter;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Controller;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.footballbooking.chat.application.ChatProperties;
import com.footballbooking.config.security.DatabaseUserJwtAuthenticationConverter;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

/** Real STOMP transport and broker, with account storage replaced to avoid requiring Docker. */
class ChatSessionRevocationTransportTests {
	@TempDir Path directory;
	private Tomcat tomcat;
	private AnnotationConfigWebApplicationContext app;
	private WebSocketStompClient client;
	private User user;

	@BeforeEach
	void start() throws Exception {
		tomcat = new Tomcat();
		tomcat.setBaseDir(directory.toString());
		tomcat.setPort(0);
		tomcat.getConnector();
		var context = tomcat.addContext("", directory.toString());
		context.setParentClassLoader(getClass().getClassLoader());
		context.addServletContainerInitializer(new WsSci(), Set.of());
		app = new AnnotationConfigWebApplicationContext();
		app.setServletContext(context.getServletContext());
		// Exercise timer scheduling without spending most of the assertion window waiting.
		app.getEnvironment().getPropertySources().addFirst(new MapPropertySource("transport-test", Map.of(
				"app.chat.websocket.security.authentication-timeout", "3s")));
		app.register(TestConfiguration.class);
		Tomcat.addServlet(context, "dispatcher", new DispatcherServlet(app)).setLoadOnStartup(1);
		context.addServletMappingDecoded("/", "dispatcher");
		tomcat.start();
		user = User.createCustomer("user@example.test", null, "old-hash", "User");
		ReflectionTestUtils.setField(user, "id", 7L);
		when(app.getBean(UserRepository.class).findById(7L)).thenAnswer(ignored -> Optional.of(user));
		client = new WebSocketStompClient(new StandardWebSocketClient());
		client.setMessageConverter(new SimpleMessageConverter());
		client.setDefaultHeartbeat(new long[] {0, 0});
		client.start();
	}

	@AfterEach
	void stop() throws Exception {
		if (client != null) client.stop();
		if (tomcat != null) tomcat.stop();
		if (app != null) app.close();
		if (tomcat != null) tomcat.destroy();
	}

	@Test
	void oldSubscriptionCannotReceiveAfterPasswordChangeButNewSessionCan() throws Exception {
		var oldSession = connect("old", Instant.now().plusSeconds(60));
		var oldEvents = subscribe(oldSession);
		warmUp(oldEvents);
		user.changePassword("new-hash");
		var newSession = connect("new", Instant.now().plusSeconds(60));
		var newEvents = subscribe(newSession);
		warmUp(newEvents);
		oldEvents.clear();
		newEvents.clear();
		send("after-change");
		assertThat(newEvents.poll(5, TimeUnit.SECONDS)).isEqualTo("after-change");
		assertThat(oldEvents.poll(300, TimeUnit.MILLISECONDS)).isNull();
		assertThatThrownBy(() -> connectWithExistingToken("old")).isInstanceOf(Exception.class);
	}

	@Test
	void staleSessionCannotSendAfterAccountIsBlockedAndReactivated() throws Exception {
		var session = connect("old", Instant.now().plusSeconds(60));
		warmUp(subscribe(session));
		user.block();
		user.activate();
		var probe = app.getBean(PresenceProbe.class);
		session.send("/app/chat.presence", new byte[0]);
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (session.isConnected() && System.nanoTime() < deadline) Thread.sleep(20);
		assertThat(session.isConnected()).isFalse();
		assertThat(probe.calls.get()).isZero();
	}

	@Test
	void idleSessionClosesAtTokenExpiryWithoutClientActivity() throws Exception {
		// Allow the STOMP handshake to finish before exercising idle expiry.
		var session = connect("short", Instant.now().plusSeconds(8));
		assertThat(session.isConnected()).isTrue();
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
		while (session.isConnected() && System.nanoTime() < deadline) Thread.sleep(20);
		assertThat(session.isConnected()).isFalse();
	}

	private StompSession connect(String token, Instant expiresAt) throws Exception {
		Jwt jwt = Jwt.withTokenValue(token).header("alg", "HS256").subject("7")
				.issuedAt(Instant.now()).expiresAt(expiresAt).claim("role", "CUSTOMER")
				.claim("auth_version", user.getAuthVersion()).build();
		when(app.getBean(JwtDecoder.class).decode(token)).thenReturn(jwt);
		return connectWithExistingToken(token);
	}

	@Test
	void excessSubscriptionsCloseTheRealTransport() throws Exception {
		var session = connect("subscriptions", Instant.now().plusSeconds(60));
		for (int i = 0; i < 5; i++) subscribe(session);
		awaitClosed(session);
	}

	@Test
	void inboundFloodIsBoundedBeforeTheController() throws Exception {
		var session = connect("flood", Instant.now().plusSeconds(60));
		session.send("/app/chat.presence", new byte[0]);
		long firstMessageDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (app.getBean(PresenceProbe.class).calls.get() == 0 && System.nanoTime() < firstMessageDeadline) Thread.sleep(20);
		assertThat(app.getBean(PresenceProbe.class).calls.get()).isPositive();
		for (int i = 0; i < 130 && session.isConnected(); i++) {
			try { session.send("/app/chat.presence", new byte[0]); }
			catch (IllegalStateException | MessageDeliveryException disconnected) {
				// Closing can race with sendAsync and be wrapped by DefaultStompSession.
				// The assertion below still requires the transport to actually close.
				break;
			}
		}
		awaitClosed(session);
		assertThat(app.getBean(PresenceProbe.class).calls.get()).isLessThanOrEqualTo(119);
	}

	@Test
	void socketWithoutStompAuthenticationClosesAtTheDeadline() throws Exception {
		CountDownLatch closed = new CountDownLatch(1);
		AtomicReference<CloseStatus> closeStatus = new AtomicReference<>();
		WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
		handshake.setOrigin("http://localhost:5173");
		// The client handshake has its own budget before checking the server's close frame.
		var socket = new StandardWebSocketClient().execute(new TextWebSocketHandler() {
			@Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
				closeStatus.set(status);
				closed.countDown();
			}
		}, handshake, URI.create("ws://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/ws"))
				.get(15, TimeUnit.SECONDS);
		assertThat(closed.await(9, TimeUnit.SECONDS))
				.as("unauthenticated socket receives a close frame")
				.isTrue();
		assertThat(closeStatus.get().getCode()).isEqualTo(1008);
		// Tomcat calls the endpoint before changing CLOSING to CLOSED.
		long closingDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (socket.isOpen() && System.nanoTime() < closingDeadline) Thread.sleep(20);
		assertThat(socket.isOpen()).isFalse();
		verify(app.getBean(UserRepository.class), never()).findById(anyLong());
	}

	private void awaitClosed(StompSession session) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (session.isConnected() && System.nanoTime() < deadline) Thread.sleep(20);
		assertThat(session.isConnected()).isFalse();
	}

	private StompSession connectWithExistingToken(String token) throws Exception {
		WebSocketHttpHeaders handshake = new WebSocketHttpHeaders();
		handshake.setOrigin("http://localhost:5173");
		StompHeaders headers = new StompHeaders();
		headers.add("Authorization", "Bearer " + token);
		return client.connectAsync("ws://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/ws",
				handshake, headers, new StompSessionHandlerAdapter() {}).get(5, TimeUnit.SECONDS);
	}

	private LinkedBlockingQueue<String> subscribe(StompSession session) {
		var events = new LinkedBlockingQueue<String>();
		session.subscribe("/user/queue/chat-events", new StompFrameHandler() {
			public Type getPayloadType(StompHeaders headers) { return byte[].class; }
			public void handleFrame(StompHeaders headers, Object payload) {
				events.add(new String((byte[]) payload, java.nio.charset.StandardCharsets.UTF_8));
			}
		});
		return events;
	}

	private void warmUp(LinkedBlockingQueue<String> events) throws Exception {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		while (System.nanoTime() < deadline) {
			send("warm-up");
			if (events.poll(100, TimeUnit.MILLISECONDS) != null) return;
		}
		throw new AssertionError("Subscription did not receive a baseline event");
	}

	private void send(String payload) {
		app.getBean(SimpMessagingTemplate.class).convertAndSendToUser("7", "/queue/chat-events", payload);
	}

	@Configuration
	@EnableWebMvc
	@Import({ChatWebSocketConfig.class, ChatSessionSecurityService.class,
			JwtStompAuthenticationInterceptor.class, ChatMessageAuthorizationInterceptor.class,
			ChatInboundTrafficInterceptor.class})
	static class TestConfiguration {
		@Bean Clock clock() { return Clock.systemUTC(); }
		@Bean UserRepository users() { return mockInTestClassLoader(UserRepository.class); }
		@Bean JwtDecoder decoder() { return mockInTestClassLoader(JwtDecoder.class); }
		private static <T> T mockInTestClassLoader(Class<T> type) {
			// Tomcat initializes beans with a disposable webapp context loader.
			// Mockito caches generated classes across tests, so use the test loader.
			Thread thread = Thread.currentThread();
			ClassLoader previous = thread.getContextClassLoader();
			try {
				thread.setContextClassLoader(ChatSessionRevocationTransportTests.class.getClassLoader());
				return mock(type);
			} finally {
				thread.setContextClassLoader(previous);
			}
		}
		@Bean DatabaseUserJwtAuthenticationConverter converter(UserRepository users) {
			return new DatabaseUserJwtAuthenticationConverter(users);
		}
		@Bean PresenceProbe probe() { return new PresenceProbe(); }
		@Bean ChatProperties chatProperties() {
			return new ChatProperties(4000, 5, Duration.ofMinutes(15), Duration.ofSeconds(5), true,
					new ChatProperties.WebSocket(List.of("http://localhost:5173"), Duration.ZERO,
							Duration.ZERO, 16384, 524288, Duration.ofSeconds(10)));
		}
	}

	@Controller
	static class PresenceProbe {
		final AtomicInteger calls = new AtomicInteger();
		@MessageMapping("/chat.presence")
		public void presence() { calls.incrementAndGet(); }
	}
}
