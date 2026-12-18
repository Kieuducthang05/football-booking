package com.footballbooking.safety;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.admin.domain.AdminAuditLog;
import com.footballbooking.admin.infrastructure.AdminAuditLogRepository;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.safety.application.UserBlockService;
import com.footballbooking.safety.domain.ContentReportStatus;
import com.footballbooking.safety.infrastructure.ContentReportRepository;
import com.footballbooking.safety.infrastructure.UserBlockRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class SafetyIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserBlockRepository userBlockRepository;

	@Autowired
	private ContentReportRepository contentReportRepository;

	@Autowired
	private AdminAuditLogRepository adminAuditLogRepository;

	@Autowired
	private UserBlockService userBlockService;

	@BeforeEach
	void setUp() {
		cleanDatabase();
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void blockIsIdempotentListsPublicSummaryAndUnblockIsIdempotent() throws Exception {
		User blocker = createUser("blocker@example.com", "Blocker", UserRole.CUSTOMER);
		User blocked = createUser("blocked@example.com", "Blocked User", UserRole.OWNER);
		String blockerToken = tokenService.createAccessToken(blocker);

		mockMvc.perform(put("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(blockerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.userId").value(blocked.getId()))
				.andExpect(jsonPath("$.fullName").value("Blocked User"))
				.andExpect(jsonPath("$.role").value("OWNER"))
				.andExpect(jsonPath("$.blockedAt").isNotEmpty())
				.andExpect(jsonPath("$.email").doesNotExist());
		mockMvc.perform(put("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(blockerToken)))
				.andExpect(status().isOk());

		assertThat(userBlockRepository.count()).isEqualTo(1);
		assertThat(userBlockService.hasBlocked(blocker.getId(), blocked.getId())).isTrue();
		assertThat(userBlockService.isBlockedEitherDirection(blocked.getId(), blocker.getId())).isTrue();
		assertThat(userBlockService.findBlockedUserIdsInEitherDirection(blocker.getId()))
				.containsExactly(blocked.getId());

		mockMvc.perform(get("/api/users/me/blocks")
				.header("Authorization", bearer(blockerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].userId").value(blocked.getId()))
				.andExpect(jsonPath("$.totalElements").value(1));

		mockMvc.perform(delete("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(blockerToken)))
				.andExpect(status().isNoContent());
		mockMvc.perform(delete("/api/users/{id}/block", blocked.getId())
				.header("Authorization", bearer(blockerToken)))
				.andExpect(status().isNoContent());
		assertThat(userBlockService.isBlockedEitherDirection(blocker.getId(), blocked.getId()))
				.isFalse();
	}

	@Test
	void cannotBlockSelfOrAnInactiveOrMissingUser() throws Exception {
		User blocker = createUser("block-validation@example.com", "Blocker", UserRole.CUSTOMER);
		User inactive = createUser("inactive-target@example.com", "Inactive", UserRole.CUSTOMER);
		inactive.block();
		userRepository.saveAndFlush(inactive);
		String token = tokenService.createAccessToken(blocker);

		mockMvc.perform(put("/api/users/{id}/block", blocker.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("SELF_BLOCK_NOT_ALLOWED"));
		mockMvc.perform(put("/api/users/{id}/block", inactive.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isNotFound());
		mockMvc.perform(put("/api/users/{id}/block", Long.MAX_VALUE)
				.header("Authorization", bearer(token)))
				.andExpect(status().isNotFound());
		assertThat(userBlockRepository.count()).isZero();
	}

	@Test
	void userReportValidatesTargetAndRejectsDuplicatePendingReport() throws Exception {
		User reporter = createUser("reporter@example.com", "Reporter", UserRole.CUSTOMER);
		User target = createUser("reported-user@example.com", "Reported User", UserRole.CUSTOMER);
		String reporterToken = tokenService.createAccessToken(reporter);

		JsonNode created = createUserReport(
				reporterToken,
				target.getId(),
				"  Repeated   abusive messages  ",
				201);
		assertThat(created.get("status").asText()).isEqualTo("PENDING");
		assertThat(created.get("description").asText()).isEqualTo("Repeated abusive messages");

		JsonNode duplicate = createUserReport(
				reporterToken,
				target.getId(),
				"Again",
				409);
		assertThat(duplicate.get("code").asText()).isEqualTo("CONTENT_REPORT_ALREADY_PENDING");
		assertThat(contentReportRepository.count()).isEqualTo(1);

		mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(reporterToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"targetType":"USER","targetId":%d,"reason":"OTHER"}
						""".formatted(reporter.getId())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("SELF_REPORT_NOT_ALLOWED"));
		mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(reporterToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"targetType":"USER","targetId":%d,"reason":"OTHER"}
						""".formatted(Long.MAX_VALUE)))
				.andExpect(status().isNotFound());
	}

	@Test
	void onlyAdminCanListInspectAndResolveReportsAndResolutionIsAudited() throws Exception {
		User reporter = createUser("report-admin-source@example.com", "Reporter", UserRole.CUSTOMER);
		User target = createUser("report-admin-target@example.com", "Target", UserRole.CUSTOMER);
		User admin = createUser("report-admin@example.com", "Admin", UserRole.ADMIN);
		String reporterToken = tokenService.createAccessToken(reporter);
		String adminToken = tokenService.createAccessToken(admin);
		long reportId = createUserReport(
				reporterToken,
				target.getId(),
				"Suspicious account",
				201).get("id").asLong();

		mockMvc.perform(get("/api/admin/content-reports")
				.header("Authorization", bearer(reporterToken)))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/content-reports")
				.header("Authorization", bearer(adminToken))
				.param("status", "PENDING"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(reportId));
		mockMvc.perform(get("/api/admin/content-reports/{id}", reportId)
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.targetType").value("USER"))
				.andExpect(jsonPath("$.targetId").value(target.getId()));

		List<Long> previousAuditIds = adminAuditLogRepository
				.findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc("CONTENT_REPORT", reportId)
				.stream().map(AdminAuditLog::getId).toList();

		mockMvc.perform(patch("/api/admin/content-reports/{id}/resolve", reportId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status":"RESOLVED","resolution":"  Account reviewed; warning issued.  "}
						"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("RESOLVED"))
				.andExpect(jsonPath("$.reviewedBy").value(admin.getId()))
				.andExpect(jsonPath("$.resolution").value("Account reviewed; warning issued."))
				.andExpect(jsonPath("$.reviewedAt").isNotEmpty());
		assertThat(contentReportRepository.findById(reportId).orElseThrow().getStatus())
				.isEqualTo(ContentReportStatus.RESOLVED);

		List<AdminAuditLog> auditLogs = adminAuditLogRepository
				.findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc(
						"CONTENT_REPORT",
						reportId)
				.stream().filter(log -> !previousAuditIds.contains(log.getId())).toList();
		assertThat(auditLogs).singleElement().satisfies(log -> {
			assertThat(log.getAdminId()).isEqualTo(admin.getId());
			assertThat(log.getAction()).isEqualTo("CONTENT_REPORT_RESOLVED");
			assertThat(log.getOldValue()).isEqualTo("PENDING");
			assertThat(log.getNewValue()).isEqualTo("RESOLVED");
			assertThat(log.getReason()).isEqualTo("Account reviewed; warning issued.");
		});

		mockMvc.perform(patch("/api/admin/content-reports/{id}/resolve", reportId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"status":"REJECTED","resolution":"Changed mind"}
						"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONTENT_REPORT_ALREADY_RESOLVED"));
	}

	private JsonNode createUserReport(
			String token,
			Long targetId,
			String description,
			int expectedStatus) throws Exception {
		String response = mockMvc.perform(post("/api/content-reports")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "targetType":"USER",
						  "targetId":%d,
						  "reason":"HARASSMENT",
						  "description":%s
						}
						""".formatted(targetId, objectMapper.writeValueAsString(description))))
				.andExpect(status().is(expectedStatus))
				.andReturn()
				.getResponse()
				.getContentAsString();
		return objectMapper.readTree(response);
	}

	private User createUser(String email, String fullName, UserRole role) {
		User user = User.createCustomer(email, null, "test-password-hash", fullName);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private void cleanDatabase() {
		contentReportRepository.deleteAllInBatch();
		userBlockRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}
}
