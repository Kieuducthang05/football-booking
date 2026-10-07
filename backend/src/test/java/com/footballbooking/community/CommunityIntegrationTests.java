package com.footballbooking.community;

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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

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
import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.infrastructure.CommunityCommentRepository;
import com.footballbooking.community.infrastructure.CommunityPostMediaRepository;
import com.footballbooking.community.infrastructure.CommunityPostRepository;
import com.footballbooking.community.infrastructure.PostReactionRepository;
import com.footballbooking.file.domain.StoredFile;
import com.footballbooking.file.domain.StoredFilePurpose;
import com.footballbooking.file.domain.StoredFileStatus;
import com.footballbooking.file.infrastructure.StoredFileRepository;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.safety.infrastructure.ContentReportRepository;
import com.footballbooking.safety.infrastructure.UserBlockRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CommunityIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private CommunityPostRepository postRepository;

	@Autowired
	private CommunityPostMediaRepository mediaRepository;

	@Autowired
	private PostReactionRepository reactionRepository;

	@Autowired
	private CommunityCommentRepository commentRepository;

	@Autowired
	private StoredFileRepository storedFileRepository;

	@Autowired
	private ContentReportRepository contentReportRepository;

	@Autowired
	private UserBlockRepository userBlockRepository;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private AdminAuditLogRepository auditLogRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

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
	void postCrudMediaOwnershipAndCursorAreEnforced() throws Exception {
		User author = createUser("Author", UserRole.CUSTOMER);
		User other = createUser("Other", UserRole.OWNER);
		String authorToken = token(author);
		String otherToken = token(other);

		mockMvc.perform(post("/api/community/posts")
				.header("Authorization", bearer(authorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":\"   \",\"mediaFileIds\":[]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

		StoredFile media = createStoredFile(author, StoredFilePurpose.POST_MEDIA, "photo.png");
		JsonNode mediaPost = createPost(authorToken, null, List.of(media.getId()));
		assertThat(mediaPost.path("media").get(0).path("id").asLong()).isEqualTo(media.getId());
		assertThat(storedFileRepository.findById(media.getId()).orElseThrow().getStatus())
				.isEqualTo(StoredFileStatus.ATTACHED);

		StoredFile foreignMedia = createStoredFile(other, StoredFilePurpose.POST_MEDIA, "foreign.png");
		mockMvc.perform(post("/api/community/posts")
				.header("Authorization", bearer(authorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"mediaFileIds":[%d]}
						""".formatted(foreignMedia.getId())))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_FILE_SELECTION"));

		JsonNode first = createPost(authorToken, "First", List.of());
		JsonNode second = createPost(authorToken, "Second", List.of());
		String firstPage = mockMvc.perform(get("/api/community/posts")
				.header("Authorization", bearer(otherToken))
				.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.hasNext").value(true))
				.andReturn().getResponse().getContentAsString();
		JsonNode page = objectMapper.readTree(firstPage);
		assertThat(page.path("content").get(0).path("id").asLong()).isEqualTo(second.path("id").asLong());
		mockMvc.perform(get("/api/community/posts")
				.header("Authorization", bearer(otherToken))
				.param("size", "1")
				.param("cursor", page.path("nextCursor").asText()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(first.path("id").asLong()));

		mockMvc.perform(patch("/api/community/posts/{id}", first.path("id").asLong())
				.header("Authorization", bearer(otherToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":\"Not mine\"}"))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/community/posts/{id}", first.path("id").asLong())
				.header("Authorization", bearer(authorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":\" Updated \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.body").value("Updated"));
		mockMvc.perform(delete("/api/community/posts/{id}", first.path("id").asLong())
				.header("Authorization", bearer(authorToken)))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/community/posts/{id}", first.path("id").asLong())
				.header("Authorization", bearer(authorToken)))
				.andExpect(status().isNotFound());
	}

	@Test
	void reactionPutIsIdempotentAndConcurrentCountersRemainCorrect() throws Exception {
		User author = createUser("Post Author", UserRole.CUSTOMER);
		JsonNode post = createPost(token(author), "React here", List.of());
		long postId = post.path("id").asLong();
		List<User> reactors = new ArrayList<>();
		for (int index = 0; index < 8; index++) {
			reactors.add(createUser("Reactor " + index, UserRole.CUSTOMER));
		}

		try (var executor = Executors.newFixedThreadPool(8)) {
			CountDownLatch start = new CountDownLatch(1);
			var futures = reactors.stream().map(user -> executor.submit(() -> {
				start.await();
				return mockMvc.perform(put("/api/community/posts/{id}/reaction", postId)
						.header("Authorization", bearer(token(user)))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"type\":\"LIKE\"}"))
						.andReturn().getResponse().getStatus();
			})).toList();
			start.countDown();
			for (var future : futures) {
				assertThat(future.get()).isEqualTo(200);
			}
		}

		assertThat(postRepository.findById(postId).orElseThrow().getReactionCount()).isEqualTo(8);
		String firstReactorToken = token(reactors.getFirst());
		mockMvc.perform(put("/api/community/posts/{id}/reaction", postId)
				.header("Authorization", bearer(firstReactorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"type\":\"LIKE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.total").value(8));
		mockMvc.perform(put("/api/community/posts/{id}/reaction", postId)
				.header("Authorization", bearer(firstReactorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"type\":\"LOVE\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.total").value(8))
				.andExpect(jsonPath("$.summary.LOVE").value(1));
		mockMvc.perform(delete("/api/community/posts/{id}/reaction", postId)
				.header("Authorization", bearer(firstReactorToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.total").value(7));
		mockMvc.perform(delete("/api/community/posts/{id}/reaction", postId)
				.header("Authorization", bearer(firstReactorToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.summary.total").value(7));
	}

	@Test
	void commentsRepliesSharesAndInAppNotificationsFollowMvpRules() throws Exception {
		User author = createUser("Author", UserRole.CUSTOMER);
		User actor = createUser("Actor", UserRole.OWNER);
		String authorToken = token(author);
		String actorToken = token(actor);
		long postId = createPost(authorToken, "Original", List.of()).path("id").asLong();

		mockMvc.perform(put("/api/community/posts/{id}/reaction", postId)
				.header("Authorization", bearer(actorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"type\":\"LOVE\"}"))
				.andExpect(status().isOk());
		assertThat(notificationRepository.findAll()).isEmpty();

		JsonNode comment = createComment(actorToken, postId, "Interested");
		assertThat(notificationRepository.findAll()).singleElement()
				.extracting(item -> item.getType())
				.isEqualTo(NotificationType.POST_COMMENTED);

		JsonNode parent = createComment(authorToken, postId, "Parent");
		JsonNode reply = createReply(actorToken, parent.path("id").asLong(), "Reply");
		assertThat(notificationRepository.findAll().stream()
				.filter(item -> item.getType() == NotificationType.COMMENT_REPLIED)
				.count()).isEqualTo(1);
		mockMvc.perform(post("/api/community/comments/{id}/replies", reply.path("id").asLong())
				.header("Authorization", bearer(authorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":\"Second level\"}"))
				.andExpect(status().isNotFound());

		JsonNode shared = share(actorToken, postId, "Sharing");
		JsonNode flattened = share(authorToken, shared.path("id").asLong(), null);
		assertThat(flattened.path("sharedPost").path("id").asLong()).isEqualTo(postId);
		assertThat(postRepository.findById(postId).orElseThrow().getShareCount()).isEqualTo(2);
		assertThat(postRepository.findById(postId).orElseThrow().getCommentCount()).isEqualTo(3);

		mockMvc.perform(delete("/api/community/comments/{id}", comment.path("id").asLong())
				.header("Authorization", bearer(actorToken)))
				.andExpect(status().isNoContent());
		assertThat(postRepository.findById(postId).orElseThrow().getCommentCount()).isEqualTo(2);
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void sharedOriginalIsRedactedAcrossReadEndpointsAfterEitherDirectionBlock(boolean viewerBlocks) throws Exception {
		User author = createUser("Original author", UserRole.CUSTOMER);
		User sharer = createUser("Sharer", UserRole.CUSTOMER);
		User viewer = createUser("Viewer", UserRole.CUSTOMER);
		String viewerToken = token(viewer);
		StoredFile media = createStoredFile(author, StoredFilePurpose.POST_MEDIA, "private-photo.png");
		long originalId = createPost(token(author), "Original content", List.of(media.getId())).path("id").asLong();
		long shareId = share(token(sharer), originalId, "My commentary").path("id").asLong();
		mockMvc.perform(get("/api/community/posts/{id}", shareId)
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sharedPost.available").value(true));

		User blocker = viewerBlocks ? viewer : author;
		User blocked = viewerBlocks ? author : viewer;
		mockMvc.perform(put("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(token(blocker))))
				.andExpect(status().isOk());
		for (String endpoint : List.of("/api/community/posts", "/api/community/users/" + sharer.getId() + "/posts",
				"/api/community/posts/" + shareId)) {
			String json = mockMvc.perform(get(endpoint).header("Authorization", bearer(viewerToken)))
					.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
			JsonNode root = objectMapper.readTree(json);
			JsonNode item = root.has("content") ? root.path("content").get(0) : root;
			assertThat(item.path("id").asLong()).isEqualTo(shareId);
			assertThat(item.path("body").asText()).isEqualTo("My commentary");
			JsonNode nested = item.path("sharedPost");
			assertThat(nested.path("available").asBoolean()).isFalse();
			assertThat(nested.path("media").size()).isZero();
			for (String field : List.of("author", "body", "status", "createdAt")) {
				assertThat(nested.path(field).isNull() || nested.path(field).isMissingNode()).isTrue();
			}
			assertThat(json).doesNotContain("Original content", "Original author", "private-photo.png");
		}
		mockMvc.perform(post("/api/community/posts/{id}/shares", shareId)
				.header("Authorization", bearer(viewerToken)).contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(delete("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(token(blocker))))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/community/posts/{id}", shareId)
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.sharedPost.available").value(true))
				.andExpect(jsonPath("$.sharedPost.body").value("Original content"));
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void blockedUsersCannotReadOrReplyToEachOthersCommentThread(boolean viewerBlocks) throws Exception {
		User postAuthor = createUser("Post author", UserRole.CUSTOMER);
		User parentAuthor = createUser("Parent author", UserRole.CUSTOMER);
		User viewer = createUser("Viewer", UserRole.CUSTOMER);
		long postId = createPost(token(postAuthor), "Shared discussion", List.of()).path("id").asLong();
		long parentId = createComment(token(parentAuthor), postId, "Parent text").path("id").asLong();
		createReply(token(postAuthor), parentId, "Visible reply");
		String viewerToken = token(viewer);
		mockMvc.perform(get("/api/community/comments/{id}/replies", parentId)
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isOk());

		User blocker = viewerBlocks ? viewer : parentAuthor;
		User blocked = viewerBlocks ? parentAuthor : viewer;
		mockMvc.perform(put("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(token(blocker))))
				.andExpect(status().isOk());
		long repliesBefore = commentRepository.count();
		long notificationsBefore = notificationRepository.count();
		mockMvc.perform(get("/api/community/comments/{id}/replies", parentId)
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/community/comments/{id}/replies", parentId)
				.header("Authorization", bearer(viewerToken))
				.contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Blocked reply\"}"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("USER_INTERACTION_BLOCKED"));
		assertThat(commentRepository.count()).isEqualTo(repliesBefore);
		assertThat(notificationRepository.count()).isEqualTo(notificationsBefore);
		mockMvc.perform(delete("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(token(blocker))))
				.andExpect(status().isNoContent());
		createReply(viewerToken, parentId, "Allowed again");
	}

	@Test
	void blockReportModerationAuditAndCounterRebuildAreEnforced() throws Exception {
		User author = createUser("Author", UserRole.CUSTOMER);
		User viewer = createUser("Viewer", UserRole.CUSTOMER);
		User admin = createUser("Admin", UserRole.ADMIN);
		String authorToken = token(author);
		String viewerToken = token(viewer);
		String adminToken = token(admin);
		long postId = createPost(authorToken, "Moderate me", List.of()).path("id").asLong();

		mockMvc.perform(put("/api/users/{id}/block", author.getId())
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/community/posts")
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(0));
		mockMvc.perform(get("/api/community/posts/{id}", postId)
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/users/{id}/block", author.getId())
				.header("Authorization", bearer(viewerToken)))
				.andExpect(status().isNoContent());

		String reportBody = """
				{"targetType":"POST","targetId":%d,"reason":"SPAM","description":"Repeated spam"}
				""".formatted(postId);
		mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(viewerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(reportBody))
				.andExpect(status().isCreated());
		mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(viewerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(reportBody))
				.andExpect(status().isConflict());
		mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(authorToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content(reportBody))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SELF_REPORT_NOT_ALLOWED"));

		mockMvc.perform(patch("/api/admin/community/posts/{id}/hide", postId)
				.header("Authorization", bearer(viewerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"Policy violation\"}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(patch("/api/admin/community/posts/{id}/hide", postId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"Policy violation\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("HIDDEN"));
		assertThat(postRepository.findById(postId).orElseThrow().getStatus())
				.isEqualTo(CommunityContentStatus.HIDDEN);
		assertThat(auditLogRepository.findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc(
				"COMMUNITY_POST", postId))
				.extracting(item -> item.getAction())
				.contains("COMMUNITY_POST_HIDDEN");

		mockMvc.perform(patch("/api/admin/community/posts/{id}/restore", postId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"Appeal accepted\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE"));

		jdbcTemplate.update("""
				update community_posts
				set reaction_count = 99, comment_count = 99, share_count = 99
				where id = ?
				""", postId);
		mockMvc.perform(post("/api/admin/community/counters/rebuild")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk());
		var rebuilt = postRepository.findById(postId).orElseThrow();
		assertThat(rebuilt.getReactionCount()).isZero();
		assertThat(rebuilt.getCommentCount()).isZero();
		assertThat(rebuilt.getShareCount()).isZero();
	}

	private JsonNode createPost(String token, String body, List<Long> mediaIds) throws Exception {
		String request = "{\"body\":%s,\"mediaFileIds\":%s}".formatted(
				objectMapper.writeValueAsString(body),
				objectMapper.writeValueAsString(mediaIds));
		String response = mockMvc.perform(post("/api/community/posts")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content(request))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response);
	}

	private JsonNode createComment(String token, long postId, String body) throws Exception {
		String response = mockMvc.perform(post("/api/community/posts/{id}/comments", postId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":" + objectMapper.writeValueAsString(body) + "}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response);
	}

	private JsonNode createReply(String token, long commentId, String body) throws Exception {
		String response = mockMvc.perform(post("/api/community/comments/{id}/replies", commentId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":" + objectMapper.writeValueAsString(body) + "}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response);
	}

	private JsonNode share(String token, long postId, String body) throws Exception {
		String response = mockMvc.perform(post("/api/community/posts/{id}/shares", postId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"body\":" + objectMapper.writeValueAsString(body) + "}"))
				.andExpect(status().isCreated())
				.andReturn().getResponse().getContentAsString();
		return objectMapper.readTree(response);
	}

	private StoredFile createStoredFile(
			User uploader,
			StoredFilePurpose purpose,
			String name) {
		Instant now = Instant.now();
		return storedFileRepository.saveAndFlush(StoredFile.temporary(
				uploader.getId(),
				purpose,
				name,
				"image/png",
				8,
				"community-test-" + System.nanoTime(),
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
		contentReportRepository.deleteAllInBatch();
		userBlockRepository.deleteAllInBatch();
		mediaRepository.deleteAllInBatch();
		reactionRepository.deleteAllInBatch();
		commentRepository.deleteAllInBatch();
		postRepository.deleteAllInBatch();
		storedFileRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}
}
