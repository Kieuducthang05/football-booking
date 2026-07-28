package com.footballbooking.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.lang.reflect.Type;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.converter.SimpleMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class ChatWebSocketIntegrationTests extends PostgresIntegrationTest {

	private static final Duration EVENT_TIMEOUT = Duration.ofSeconds(5);

	@LocalServerPort
	private int port;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private WebSocketStompClient stompClient;
	private final List<StompSession> sessions = new CopyOnWriteArrayList<>();

	@BeforeEach
	void setUp() {
		cleanDatabase();
		stompClient = new WebSocketStompClient(new StandardWebSocketClient());
		stompClient.setMessageConverter(new SimpleMessageConverter());
		stompClient.setDefaultHeartbeat(new long[] {0, 0});
		stompClient.start();
	}

	@AfterEach
	void tearDown() {
		for (StompSession session : sessions) {
			if (session.isConnected()) {
				session.disconnect();
			}
		}
		sessions.clear();
		if (stompClient != null) {
			stompClient.stop();
		}
		cleanDatabase();
	}

	@Test
	void realSocketDeliversOnlyUserEventsAndRejectsUnauthorizedTyping() throws Exception {
		User sender = createUser("Socket Sender", UserRole.CUSTOMER);
		User recipient = createUser("Socket Recipient", UserRole.OWNER);
		User outsider = createUser("Socket Outsider", UserRole.OWNER_STAFF);
		String senderToken = tokenService.createAccessToken(sender);
		String recipientToken = tokenService.createAccessToken(recipient);
		String outsiderToken = tokenService.createAccessToken(outsider);
		long conversationId = createConversation(senderToken, recipient.getId());

		BlockingQueue<JsonNode> senderEvents = new LinkedBlockingQueue<>();
		BlockingQueue<JsonNode> senderErrors = new LinkedBlockingQueue<>();
		BlockingQueue<JsonNode> recipientEvents = new LinkedBlockingQueue<>();
		BlockingQueue<JsonNode> outsiderEvents = new LinkedBlockingQueue<>();
		BlockingQueue<JsonNode> outsiderErrors = new LinkedBlockingQueue<>();
		StompSession senderSession = connect(senderToken);
		StompSession recipientSession = connect(recipientToken);
		StompSession outsiderSession = connect(outsiderToken);
		subscribe(senderSession, "/user/queue/chat-events", senderEvents);
		subscribe(senderSession, "/user/queue/chat-errors", senderErrors);
		subscribe(recipientSession, "/user/queue/chat-events", recipientEvents);
		subscribe(outsiderSession, "/user/queue/chat-events", outsiderEvents);
		subscribe(outsiderSession, "/user/queue/chat-errors", outsiderErrors);
		Thread.sleep(200);

		UUID clientMessageId = UUID.randomUUID();
		mockMvc.perform(post(
				"/api/chat/conversations/{conversationId}/messages",
				conversationId)
				.header("Authorization", bearer(senderToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "clientMessageId":"%s",
						  "content":"Tin nhắn qua socket thật",
						  "attachmentFileIds":[]
						}
						""".formatted(clientMessageId)))
				.andExpect(status().isCreated());

		JsonNode recipientMessage =
				awaitEvent(recipientEvents, "MESSAGE_CREATED", EVENT_TIMEOUT);
		assertThat(recipientMessage).isNotNull();
		assertThat(recipientMessage.path("conversationId").asLong())
				.isEqualTo(conversationId);
		assertThat(recipientMessage.path("payload").path("clientMessageId").asText())
				.isEqualTo(clientMessageId.toString());
		assertThat(awaitEvent(senderEvents, "MESSAGE_CREATED", EVENT_TIMEOUT))
				.isNotNull();
		assertThat(awaitEvent(
				outsiderEvents,
				"MESSAGE_CREATED",
				Duration.ofMillis(500)))
				.isNull();

		sendJson(
				senderSession,
				"/app/chat.typing",
				"{\"conversationId\":" + conversationId + ",\"typing\":true}");
		JsonNode typing = awaitEvent(
				recipientEvents,
				"TYPING_STARTED",
				EVENT_TIMEOUT);
		assertThat(typing).isNotNull();
		assertThat(typing.path("payload").path("userId").asLong())
				.isEqualTo(sender.getId());

		sendJson(
				outsiderSession,
				"/app/chat.typing",
				"{\"conversationId\":" + conversationId + ",\"typing\":true}");
		JsonNode outsiderError = outsiderErrors.poll(
				EVENT_TIMEOUT.toMillis(),
				TimeUnit.MILLISECONDS);
		assertThat(outsiderError).isNotNull();
		assertThat(outsiderError.path("code").asText())
				.isEqualTo("CHAT_EVENT_REJECTED");

		mockMvc.perform(put("/api/users/{userId}/block", recipient.getId())
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isOk());
		assertThat(awaitEvent(recipientEvents, "USER_BLOCKED", EVENT_TIMEOUT))
				.isNotNull();

		sendJson(
				senderSession,
				"/app/chat.typing",
				"{\"conversationId\":" + conversationId + ",\"typing\":true}");
		JsonNode blockedError = senderErrors.poll(
				EVENT_TIMEOUT.toMillis(),
				TimeUnit.MILLISECONDS);
		assertThat(blockedError).isNotNull();
		assertThat(blockedError.path("code").asText())
				.isEqualTo("USER_INTERACTION_BLOCKED");
		assertThat(awaitEvent(
				recipientEvents,
				"TYPING_STARTED",
				Duration.ofMillis(500)))
				.isNull();
	}

	@Test
	void realSocketRejectsInvalidAndNowInactiveAccessTokens() {
		assertThatThrownBy(() -> connect("not-a-jwt"))
				.hasRootCauseInstanceOf(Exception.class);

		User user = createUser("Inactive Socket User", UserRole.CUSTOMER);
		String issuedWhileActive = tokenService.createAccessToken(user);
		user.block();
		userRepository.saveAndFlush(user);

		assertThatThrownBy(() -> connect(issuedWhileActive))
				.hasRootCauseInstanceOf(Exception.class);
	}

	private StompSession connect(String accessToken) throws Exception {
		WebSocketHttpHeaders handshakeHeaders = new WebSocketHttpHeaders();
		handshakeHeaders.setOrigin("http://localhost:5173");
		StompHeaders connectHeaders = new StompHeaders();
		connectHeaders.add("Authorization", bearer(accessToken));
		StompSession session = stompClient.connectAsync(
				URI.create("ws://127.0.0.1:" + port + "/ws"),
				handshakeHeaders,
				connectHeaders,
				new StompSessionHandlerAdapter() {
				})
				.get(5, TimeUnit.SECONDS);
		sessions.add(session);
		return session;
	}

	private void subscribe(
			StompSession session,
			String destination,
			BlockingQueue<JsonNode> messages) {
		session.subscribe(destination, new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return byte[].class;
			}

			@Override
			public void handleFrame(StompHeaders headers, Object payload) {
				try {
					messages.add(objectMapper.readTree((byte[]) payload));
				}
				catch (RuntimeException exception) {
					throw exception;
				}
				catch (Exception exception) {
					throw new AssertionError("Invalid JSON STOMP payload", exception);
				}
			}
		});
	}

	private void sendJson(
			StompSession session,
			String destination,
			String payload) {
		StompHeaders headers = new StompHeaders();
		headers.setDestination(destination);
		headers.setContentType(MediaType.APPLICATION_JSON);
		session.send(headers, payload.getBytes(StandardCharsets.UTF_8));
	}

	private JsonNode awaitEvent(
			BlockingQueue<JsonNode> events,
			String type,
			Duration timeout) throws InterruptedException {
		long deadline = System.nanoTime() + timeout.toNanos();
		while (System.nanoTime() < deadline) {
			long remaining = deadline - System.nanoTime();
			JsonNode event = events.poll(
					Math.max(1, remaining),
					TimeUnit.NANOSECONDS);
			if (event == null) {
				return null;
			}
			if (type.equals(event.path("type").asText())) {
				return event;
			}
		}
		return null;
	}

	private long createConversation(String token, Long otherUserId) throws Exception {
		String response = mockMvc.perform(post("/api/chat/conversations/direct")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"otherUserId\":" + otherUserId + "}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response).path("id").asLong();
	}

	private User createUser(String name, UserRole role) {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User user = User.createCustomer(
				name.toLowerCase().replace(' ', '-') + "-" + suffix + "@example.com",
				null,
				passwordEncoder.encode("StrongPass123"),
				name);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private void cleanDatabase() {
		jdbcTemplate.execute("TRUNCATE TABLE users RESTART IDENTITY CASCADE");
	}
}
