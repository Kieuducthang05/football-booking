package com.footballbooking.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.admin.infrastructure.AdminAuditLogRepository;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.chat.infrastructure.ChatConversationMemberRepository;
import com.footballbooking.chat.infrastructure.ChatConversationRepository;
import com.footballbooking.chat.infrastructure.ChatMessageRepository;
import com.footballbooking.file.domain.StoredFile;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.safety.infrastructure.ContentReportRepository;
import com.footballbooking.safety.infrastructure.UserBlockRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ChatIntegrationTests extends PostgresIntegrationTest {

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
	private ChatConversationRepository conversationRepository;

	@Autowired
	private ChatConversationMemberRepository memberRepository;

	@Autowired
	private ChatMessageRepository messageRepository;

	@Autowired
	private StoredFileRepository storedFileRepository;

	@Autowired
	private UserBlockRepository userBlockRepository;

	@Autowired
	private ContentReportRepository reportRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private AdminAuditLogRepository auditLogRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		cleanDatabase();
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void directConversationIsUniqueSearchableAndPrivate() throws Exception {
		User first = createUser("First Customer", UserRole.CUSTOMER);
		User second = createUser("Second Owner", UserRole.OWNER);
		User outsider = createUser("Outside User", UserRole.OWNER_STAFF);
		User inactive = createUser("Inactive User", UserRole.CUSTOMER);
		inactive.block();
		userRepository.saveAndFlush(inactive);
		String firstToken = token(first);

		String searchResponse = mockMvc.perform(get("/api/chat/users")
				.header("Authorization", bearer(firstToken))
				.param("query", "Se")
				.param("page", "0")
				.param("size", "20"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].email").doesNotExist())
				.andExpect(jsonPath("$.content[0].phone").doesNotExist())
				.andExpect(jsonPath("$.content[0].online").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		assertThat(objectMapper.readTree(searchResponse).path("content"))
				.anySatisfy(user -> assertThat(user.path("id").asLong())
						.isEqualTo(second.getId()));

		long conversationId = createConversation(firstToken, second.getId()).path("id").asLong();
		long repeatedId = createConversation(firstToken, second.getId()).path("id").asLong();
		assertThat(repeatedId).isEqualTo(conversationId);
		assertThat(conversationRepository.count()).isEqualTo(1);
		assertThat(memberRepository.count()).isEqualTo(2);

		mockMvc.perform(get("/api/chat/conversations/{id}", conversationId)
				.header("Authorization", bearer(token(outsider))))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/chat/conversations/direct")
				.header("Authorization", bearer(firstToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"otherUserId\":" + first.getId() + "}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("SELF_CHAT_NOT_ALLOWED"));
		mockMvc.perform(post("/api/chat/conversations/direct")
				.header("Authorization", bearer(firstToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"otherUserId\":" + inactive.getId() + "}"))
				.andExpect(status().isNotFound());
	}

	@Test
	void concurrentDirectRequestsStillCreateOneConversation() throws Exception {
		User first = createUser("Concurrent First", UserRole.CUSTOMER);
		User second = createUser("Concurrent Second", UserRole.OWNER);
		String firstToken = token(first);
		CountDownLatch start = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var calls = List.of(
					executor.submit(() -> {
						start.await();
						return createConversation(firstToken, second.getId()).path("id").asLong();
					}),
					executor.submit(() -> {
						start.await();
						return createConversation(firstToken, second.getId()).path("id").asLong();
					}));
			start.countDown();
			long firstId = calls.get(0).get(20, TimeUnit.SECONDS);
			long secondId = calls.get(1).get(20, TimeUnit.SECONDS);
			assertThat(firstId).isEqualTo(secondId);
		}
		assertThat(conversationRepository.count()).isEqualTo(1);
		assertThat(memberRepository.count()).isEqualTo(2);
	}

	@Test
	void messagesAreIdempotentPrivateReadableAndBlockAware() throws Exception {
		User sender = createUser("Message Sender", UserRole.CUSTOMER);
		User recipient = createUser("Message Recipient", UserRole.OWNER);
		User outsider = createUser("Message Outsider", UserRole.ADMIN);
		String senderToken = token(sender);
		String recipientToken = token(recipient);
		long conversationId =
				createConversation(senderToken, recipient.getId()).path("id").asLong();
		StoredFile attachment = createStoredFile(sender, "contract.pdf", "application/pdf");
		UUID clientMessageId = UUID.randomUUID();

		JsonNode sent = sendMessage(
				senderToken,
				conversationId,
				clientMessageId,
				"  Sân còn trống lúc 19h?  ",
				List.of(attachment.getId()));
		long messageId = sent.path("id").asLong();
		assertThat(sent.path("content").asText()).isEqualTo("Sân còn trống lúc 19h?");
		assertThat(sent.path("attachments").get(0).path("id").asLong())
				.isEqualTo(attachment.getId());

		JsonNode retried = sendMessage(
				senderToken,
				conversationId,
				clientMessageId,
				"Sẽ bị bỏ qua vì là retry",
				List.of());
		assertThat(retried.path("id").asLong()).isEqualTo(messageId);
		assertThat(messageRepository.count()).isEqualTo(1);
		assertThat(notificationRepository.findAll())
				.singleElement()
				.satisfies(notification -> assertThat(notification.getType())
						.isEqualTo(NotificationType.CHAT_MESSAGE_RECEIVED));
		assertThat(storedFileRepository.findById(attachment.getId()).orElseThrow().getStatus())
				.isEqualTo(StoredFileStatus.ATTACHED);

		mockMvc.perform(get("/api/chat/conversations/{id}", conversationId)
				.header("Authorization", bearer(recipientToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unreadCount").value(1));
		mockMvc.perform(get("/api/chat/conversations/{id}", conversationId)
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unreadCount").value(0));

		mockMvc.perform(get("/api/chat/conversations/{id}/messages", conversationId)
				.header("Authorization", bearer(token(outsider))))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/files/{id}", attachment.getId())
				.header("Authorization", bearer(token(outsider))))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/files/{id}", attachment.getId())
				.header("Authorization", bearer(recipientToken)))
				.andExpect(status().isOk());

		mockMvc.perform(patch("/api/chat/conversations/{id}/read", conversationId)
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"lastReadMessageId\":" + messageId + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lastReadMessageId").value(messageId))
				.andExpect(jsonPath("$.unreadCount").value(0));

		mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "targetType":"MESSAGE",
						  "targetId":%d,
						  "reason":"HARASSMENT",
						  "description":"Nội dung cần được kiểm tra"
						}
						""".formatted(messageId)))
				.andExpect(status().isCreated());

		mockMvc.perform(patch("/api/chat/messages/{id}", messageId)
				.header("Authorization", bearer(senderToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"content\":\"Nội dung đã sửa\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").value("Nội dung đã sửa"));
		mockMvc.perform(delete("/api/chat/messages/{id}", messageId)
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DELETED_FOR_EVERYONE"))
				.andExpect(jsonPath("$.content").value("Tin nhắn đã được thu hồi"))
				.andExpect(jsonPath("$.attachments.length()").value(0));

		mockMvc.perform(patch("/api/chat/conversations/{id}/mute", conversationId)
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"enabled\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.muted").value(true));
		sendMessage(
				senderToken,
				conversationId,
				UUID.randomUUID(),
				"Muted recipient should not get another notification",
				List.of());
		assertThat(notificationRepository.count()).isEqualTo(1);

		mockMvc.perform(put("/api/users/{id}/block", recipient.getId())
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/chat/conversations/{id}", conversationId)
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.blocked").value(true))
				.andExpect(jsonPath("$.blockedByMe").value(true))
				.andExpect(jsonPath("$.blockedByOther").value(false));
		mockMvc.perform(get("/api/chat/conversations/{id}", conversationId)
				.header("Authorization", bearer(recipientToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.blockedByMe").value(false))
				.andExpect(jsonPath("$.blockedByOther").value(true));
		mockMvc.perform(post("/api/chat/conversations/{id}/messages", conversationId)
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"clientMessageId":"%s","content":"Blocked"}
						""".formatted(UUID.randomUUID())))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("USER_INTERACTION_BLOCKED"));
		mockMvc.perform(delete("/api/users/{id}/block", recipient.getId())
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isNoContent());
		sendMessage(
				recipientToken,
				conversationId,
				UUID.randomUUID(),
				"Unblocked",
				List.of());
	}

	@Test
	void messageValidationOwnershipAndReadStateCannotBeBypassed() throws Exception {
		User sender = createUser("Validation Sender", UserRole.CUSTOMER);
		User recipient = createUser("Validation Recipient", UserRole.OWNER);
		User outsider = createUser("Validation Outsider", UserRole.CUSTOMER);
		String senderToken = token(sender);
		String recipientToken = token(recipient);
		String outsiderToken = token(outsider);
		long conversationId =
				createConversation(senderToken, recipient.getId()).path("id").asLong();

		mockMvc.perform(post("/api/chat/conversations/{id}/messages", conversationId)
				.header("Authorization", bearer(senderToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"clientMessageId":"%s","content":"   ","attachmentFileIds":[]}
						""".formatted(UUID.randomUUID())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		mockMvc.perform(post("/api/chat/conversations/{id}/messages", conversationId)
				.header("Authorization", bearer(senderToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(new SendRequest(
						UUID.randomUUID(),
						"x".repeat(4001),
						List.of()))))
				.andExpect(status().isBadRequest());
		mockMvc.perform(post("/api/chat/conversations/{id}/messages", conversationId)
				.header("Authorization", bearer(outsiderToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"clientMessageId":"%s","content":"Intrusion"}
						""".formatted(UUID.randomUUID())))
				.andExpect(status().isNotFound());

		StoredFile foreignAttachment = createStoredFile(
				outsider,
				"foreign.pdf",
				"application/pdf");
		mockMvc.perform(post("/api/chat/conversations/{id}/messages", conversationId)
				.header("Authorization", bearer(senderToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(new SendRequest(
						UUID.randomUUID(),
						null,
						List.of(foreignAttachment.getId())))))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_FILE_SELECTION"));

		long firstMessageId = sendMessage(
				senderToken,
				conversationId,
				UUID.randomUUID(),
				"First",
				List.of()).path("id").asLong();
		long secondMessageId = sendMessage(
				senderToken,
				conversationId,
				UUID.randomUUID(),
				"Second",
				List.of()).path("id").asLong();
		mockMvc.perform(patch("/api/chat/messages/{id}", firstMessageId)
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"content\":\"Not mine\"}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/chat/messages/{id}", firstMessageId)
				.header("Authorization", bearer(recipientToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(patch("/api/chat/conversations/{id}/read", conversationId)
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"lastReadMessageId\":" + secondMessageId + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lastReadMessageId").value(secondMessageId));
		mockMvc.perform(patch("/api/chat/conversations/{id}/read", conversationId)
				.header("Authorization", bearer(recipientToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"lastReadMessageId\":" + firstMessageId + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lastReadMessageId").value(secondMessageId));
	}

	@Test
	void historyCursorAndReportedContextAuditAreEnforced() throws Exception {
		User first = createUser("History First", UserRole.CUSTOMER);
		User second = createUser("History Second", UserRole.OWNER);
		User admin = createUser("History Admin", UserRole.ADMIN);
		String firstToken = token(first);
		String secondToken = token(second);
		long conversationId =
				createConversation(firstToken, second.getId()).path("id").asLong();
		long firstMessageId = sendMessage(
				firstToken,
				conversationId,
				UUID.randomUUID(),
				"First message",
				List.of()).path("id").asLong();
		sendMessage(
				secondToken,
				conversationId,
				UUID.randomUUID(),
				"Second message",
				List.of());

		JsonNode firstPage = objectMapper.readTree(mockMvc.perform(
				get("/api/chat/conversations/{id}/messages", conversationId)
						.header("Authorization", bearer(firstToken))
						.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.hasNext").value(true))
				.andReturn().getResponse().getContentAsString());
		JsonNode secondPage = objectMapper.readTree(mockMvc.perform(
				get("/api/chat/conversations/{id}/messages", conversationId)
						.header("Authorization", bearer(firstToken))
						.param("size", "1")
						.param("before", firstPage.path("nextCursor").asText()))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString());
		assertThat(firstPage.path("content").get(0).path("id").asLong())
				.isNotEqualTo(secondPage.path("content").get(0).path("id").asLong());

		JsonNode report = objectMapper.readTree(mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(secondToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "targetType":"MESSAGE",
						  "targetId":%d,
						  "reason":"OTHER",
						  "description":"Kiểm tra ngữ cảnh"
						}
						""".formatted(firstMessageId)))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString());
		long reportId = report.path("id").asLong();
		mockMvc.perform(get("/api/admin/content-reports/{id}/message-context", reportId)
				.header("Authorization", bearer(token(admin)))
				.param("auditReason", "Điều tra báo cáo tin nhắn hợp lệ"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.reportedMessageId").value(firstMessageId))
				.andExpect(jsonPath("$.messages[0].senderName").exists());
		assertThat(auditLogRepository
				.findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc(
						"CONTENT_REPORT",
						reportId))
				.anyMatch(log -> "CHAT_REPORT_CONTEXT_VIEWED".equals(log.getAction()));
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void eitherBlockDirectionPreventsEditingButStillAllowsWithdrawal(boolean recipientBlocksSender)
			throws Exception {
		User sender = createUser("Edit sender", UserRole.CUSTOMER);
		User recipient = createUser("Edit recipient", UserRole.OWNER);
		String senderToken = token(sender);
		String recipientToken = token(recipient);
		long conversationId = createConversation(senderToken, recipient.getId()).get("id").asLong();
		long messageId = sendMessage(senderToken, conversationId, UUID.randomUUID(), "original", List.of())
				.get("id").asLong();
		String blockerToken = recipientBlocksSender ? recipientToken : senderToken;
		Long blockedId = recipientBlocksSender ? sender.getId() : recipient.getId();
		mockMvc.perform(put("/api/users/{id}/block", blockedId)
				.header("Authorization", bearer(blockerToken))).andExpect(status().isOk());

		mockMvc.perform(patch("/api/chat/messages/{id}", messageId)
				.header("Authorization", bearer(senderToken))
				.contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"replacement\"}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("USER_INTERACTION_BLOCKED"));
		assertThat(messageRepository.findById(messageId).orElseThrow().getContent()).isEqualTo("original");
		assertThat(messageRepository.findById(messageId).orElseThrow().getEditedAt()).isNull();

		mockMvc.perform(delete("/api/chat/messages/{id}", messageId)
				.header("Authorization", bearer(senderToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("DELETED_FOR_EVERYONE"));
	}

	private JsonNode createConversation(String token, Long otherUserId) throws Exception {
		String response = mockMvc.perform(post("/api/chat/conversations/direct")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"otherUserId\":" + otherUserId + "}"))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response);
	}

	private JsonNode sendMessage(
			String token,
			long conversationId,
			UUID clientMessageId,
			String content,
			List<Long> attachmentIds) throws Exception {
		String response = mockMvc.perform(post(
				"/api/chat/conversations/{id}/messages",
				conversationId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(new SendRequest(
						clientMessageId,
						content,
						attachmentIds))))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response);
	}

	private StoredFile createStoredFile(
			User uploader,
			String name,
			String contentType) {
		Instant now = Instant.now();
		return storedFileRepository.saveAndFlush(StoredFile.temporary(
				uploader.getId(),
				StoredFilePurpose.CHAT_ATTACHMENT,
				name,
				contentType,
				8,
				"chat-test-" + System.nanoTime(),
				"0".repeat(64),
				now,
				now.plus(1, ChronoUnit.HOURS)));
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

	private String token(User user) {
		return tokenService.createAccessToken(user);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private void cleanDatabase() {
		notificationRepository.deleteAllInBatch();
		reportRepository.deleteAllInBatch();
		userBlockRepository.deleteAllInBatch();
		jdbcTemplate.execute("""
				TRUNCATE TABLE
				  chat_message_attachments,
				  chat_conversation_members,
				  chat_messages,
				  chat_conversations
				RESTART IDENTITY CASCADE
				""");
		storedFileRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private record SendRequest(
			UUID clientMessageId,
			String content,
			List<Long> attachmentFileIds) {
	}
}
