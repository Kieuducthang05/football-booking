package com.footballbooking.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.admin.domain.AdminAuditLog;
import com.footballbooking.admin.infrastructure.AdminAuditLogRepository;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.notification.application.NotificationEmailSender;
import com.footballbooking.notification.domain.Notification;
import com.footballbooking.notification.domain.NotificationType;
import com.footballbooking.notification.infrastructure.NotificationRepository;
import com.footballbooking.owner.infrastructure.StadiumApplicationRepository;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.api.PaymentCallbackStatus;
import com.footballbooking.payment.application.PaymentSignatureService;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(AdminNotificationIntegrationTests.FailingEmailConfiguration.class)
class AdminNotificationIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository statusHistoryRepository;

	@Autowired
        private PaymentRepository paymentRepository;

        @Autowired
        private PaymentSignatureService paymentSignatureService;

	@Autowired
	private NotificationRepository notificationRepository;

	@Autowired
	private StadiumApplicationRepository applicationRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private AdminAuditLogRepository auditLogRepository;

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
	void adminApisRequireAdminAndListsSupportFiltersAndPagination() throws Exception {
		User admin = createUser("admin-list@example.com", "System Admin", UserRole.ADMIN);
		User owner = createUser("owner-list@example.com", "Stadium Owner", UserRole.OWNER);
		User customer = createUser("customer-list@example.com", "Booking Customer", UserRole.CUSTOMER);
		Stadium pending = createStadium(owner, "Pending Arena", StadiumStatus.PENDING_APPROVAL);
		createStadium(owner, "Active Arena", StadiumStatus.ACTIVE);
		Field field = createField(pending, "Field A");
		Booking booking = createBooking(customer, field, BookingStatus.PENDING_CONFIRMATION, 8);
		String adminToken = tokenService.createAccessToken(admin);
		String customerToken = tokenService.createAccessToken(customer);

		mockMvc.perform(get("/api/admin/users"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/admin/users")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/admin/users")
				.header("Authorization", bearer(adminToken))
				.param("keyword", "owner")
				.param("role", "OWNER")
				.param("status", "ACTIVE")
				.param("page", "0")
				.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(owner.getId()))
				.andExpect(jsonPath("$.totalElements").value(1));

		mockMvc.perform(get("/api/admin/stadiums")
				.header("Authorization", bearer(adminToken))
				.param("ownerId", owner.getId().toString())
				.param("status", "PENDING_APPROVAL")
				.param("page", "0")
				.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(pending.getId()))
				.andExpect(jsonPath("$.totalElements").value(1));

		mockMvc.perform(get("/api/admin/bookings")
				.header("Authorization", bearer(adminToken))
				.param("customerId", customer.getId().toString())
				.param("stadiumId", pending.getId().toString())
				.param("status", "PENDING_CONFIRMATION"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].id").value(booking.getId()));

		mockMvc.perform(patch("/api/admin/users/{id}/status", admin.getId())
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"BLOCKED\",\"reason\":\"self lock\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ADMIN_SELF_BLOCK_NOT_ALLOWED"));
	}

	@Test
	void userModerationRequiresValidStateAndWritesImmutableAuditLogs() throws Exception {
		User admin = createUser("admin-audit@example.com", "System Admin", UserRole.ADMIN);
		User customer = createUser("customer-audit@example.com", "Customer", UserRole.CUSTOMER);
		String adminToken = tokenService.createAccessToken(admin);

		mockMvc.perform(patch("/api/admin/users/{id}/status", customer.getId())
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"BLOCKED\",\"reason\":\" abusive   activity \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("BLOCKED"));
		assertThat(userRepository.findById(customer.getId()).orElseThrow().getStatus())
				.isEqualTo(UserStatus.BLOCKED);

		List<AdminAuditLog> userLogs = auditLogRepository
				.findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc("USER", customer.getId());
		assertThat(userLogs).singleElement().satisfies(log -> {
			assertThat(log.getAdminId()).isEqualTo(admin.getId());
			assertThat(log.getAction()).isEqualTo("USER_STATUS_CHANGED");
			assertThat(log.getOldValue()).isEqualTo("ACTIVE");
			assertThat(log.getNewValue()).isEqualTo("BLOCKED");
			assertThat(log.getReason()).isEqualTo("abusive activity");
		});
		Long auditId = userLogs.getFirst().getId();
		assertThatThrownBy(() -> jdbcTemplate.update(
				"update admin_audit_logs set reason = 'tampered' where id = ?",
				auditId))
				.isInstanceOf(DataAccessException.class)
				.hasMessageContaining("admin_audit_logs are immutable");
	}

	@Test
	void bookingAndPaidPaymentCreateOwnedNotificationsWithUnreadAndMarkRead() throws Exception {
		User owner = createUser("owner-notify@example.com", "Owner", UserRole.OWNER);
		User customer = createUser("customer-notify@example.com", "Customer", UserRole.CUSTOMER);
		User other = createUser("other-notify@example.com", "Other", UserRole.CUSTOMER);
		Stadium stadium = createStadium(owner, "Notification Arena", StadiumStatus.ACTIVE);
		Field field = createField(stadium, "Notification Field");
		Booking confirmed = createBooking(customer, field, BookingStatus.PENDING_CONFIRMATION, 8);
		Booking rejected = createBooking(customer, field, BookingStatus.PENDING_CONFIRMATION, 10);
		String ownerToken = tokenService.createAccessToken(owner);
		String customerToken = tokenService.createAccessToken(customer);
		String otherToken = tokenService.createAccessToken(other);

                MvcResult paymentResult = mockMvc.perform(post("/api/payments")
                                .header("Authorization", bearer(customerToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"bookingId\":" + confirmed.getId() + ",\"method\":\"VNPAY\"}"))
                                .andExpect(status().isCreated())
                                .andReturn();
                JsonNode paymentJson = objectMapper.readTree(
                                paymentResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
                long paymentId = paymentJson.get("id").asLong();
                PaymentCallbackRequest paidCallback = new PaymentCallbackRequest(
                                paymentJson.get("paymentReference").asText(),
                                "VNPAY-NOTIFY-0001",
                                new BigDecimal("150000.00"),
                                PaymentCallbackStatus.PAID,
                                null);

                // The configured sender always throws. A successful response and committed state
                // prove that email delivery is isolated until after the business transaction commits.
                mockMvc.perform(post("/api/payments/callbacks/{provider}", PaymentProvider.VNPAY)
                                .header("X-Payment-Signature",
                                                paymentSignatureService.sign(PaymentProvider.VNPAY, paidCallback))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(paidCallback)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("PAID"));
                mockMvc.perform(patch("/api/owner/bookings/{id}/confirm", confirmed.getId())
                                .header("Authorization", bearer(ownerToken)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("CONFIRMED"));
                mockMvc.perform(patch("/api/owner/bookings/{id}/reject", rejected.getId())
                                .header("Authorization", bearer(ownerToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"reason\":\"Weather warning\"}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("REJECTED"));
		assertThat(bookingRepository.findById(confirmed.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.CONFIRMED);
		assertThat(paymentRepository.findById(paymentId).orElseThrow().getStatus())
				.isEqualTo(PaymentStatus.PAID);

		MvcResult notificationsResult = mockMvc.perform(get("/api/notifications")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(3))
				.andExpect(jsonPath("$.totalElements").value(3))
				.andReturn();
		JsonNode notifications = objectMapper.readTree(
				notificationsResult.getResponse().getContentAsString(StandardCharsets.UTF_8));
		assertThat(notifications.get("content").valueStream()
				.map(item -> item.get("type").asText()).toList())
				.containsExactlyInAnyOrder(
						"BOOKING_CONFIRMED",
						"BOOKING_REJECTED",
						"PAYMENT_PAID");
		long customerNotificationId = notifications.get("content").get(0).get("id").asLong();

		mockMvc.perform(get("/api/notifications/unread-count")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unreadCount").value(3));
		mockMvc.perform(get("/api/notifications")
				.header("Authorization", bearer(otherToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(0));
		mockMvc.perform(patch("/api/notifications/{id}/read", customerNotificationId)
				.header("Authorization", bearer(otherToken)))
				.andExpect(status().isNotFound());

		mockMvc.perform(patch("/api/notifications/{id}/read", customerNotificationId)
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.readAt").isNotEmpty());
		mockMvc.perform(patch("/api/notifications/read-all")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.updatedCount").value(2));
		mockMvc.perform(get("/api/notifications/unread-count")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.unreadCount").value(0));

		assertThat(notificationRepository.findAllByUserId(
				owner.getId(),
				org.springframework.data.domain.Pageable.unpaged()).getContent())
				.extracting(Notification::getType)
				.contains(NotificationType.PAYMENT_PAID);
	}

	@Test
	void stadiumApplicationChangesNotifyAdminAndApplicantAndAreAudited() throws Exception {
		User admin = createUser("admin-stadium-application@example.com", "Admin", UserRole.ADMIN);
		User customer = createUser("applicant@example.com", "Applicant", UserRole.CUSTOMER);
		String adminToken = tokenService.createAccessToken(admin);
		String customerToken = tokenService.createAccessToken(customer);

		MvcResult requestResult = mockMvc.perform(post("/api/stadium-applications")
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{
						  "businessName":"Applicant Football Center",
						  "contactPhone":"+84901234567",
						  "addressLine":"123 Nguyen Hue",
						  "ward":"Ben Nghe",
						  "city":"Ho Chi Minh City",
						  "googleMapsUrl":"https://maps.google.com/?q=applicant-football-center",
						  "verificationDocuments":["https://files.example.com/license.pdf"]
						}
						"""))
				.andExpect(status().isCreated())
				.andReturn();
		long requestId = objectMapper.readTree(
				requestResult.getResponse().getContentAsString(StandardCharsets.UTF_8))
				.get("id").asLong();

		mockMvc.perform(get("/api/notifications")
				.header("Authorization", bearer(adminToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].type").value("STADIUM_APPLICATION_SUBMITTED"));
		mockMvc.perform(patch("/api/admin/stadium-applications/{id}/reject", requestId)
				.header("Authorization", bearer(adminToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rejectionReason\":\"Missing company registration\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJECTED"));
		mockMvc.perform(get("/api/notifications")
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].type").value("STADIUM_APPLICATION_REJECTED"));

		assertThat(auditLogRepository.findAllByTargetTypeAndTargetIdOrderByCreatedAtAscIdAsc(
				"STADIUM_APPLICATION", requestId))
				.singleElement()
				.satisfies(log -> assertThat(log.getAction()).isEqualTo("STADIUM_APPLICATION_REJECTED"));
	}

	private void cleanDatabase() {
		notificationRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		statusHistoryRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		applicationRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private User createUser(String email, String name, UserRole role) {
		User user = User.createCustomer(email, null, "test-password-hash", name);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private Stadium createStadium(User owner, String name, StadiumStatus status) {
		return stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				name,
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				"+84901234567",
				status));
	}

	private Field createField(Stadium stadium, String name) {
		return fieldRepository.saveAndFlush(Field.create(
				stadium,
				name,
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				null));
	}

	private Booking createBooking(User customer, Field field, BookingStatus status, int startHour) {
		Booking booking = Booking.createLegacySnapshot(
				"BK-T13-" + Long.toUnsignedString(System.nanoTime()),
				customer,
				field,
				LocalDate.now(ZoneOffset.UTC).plusDays(2),
				LocalTime.of(startHour, 0),
				LocalTime.of(startHour + 1, 0),
				new BigDecimal("150000.00"),
				new BigDecimal("150000.00"),
				Instant.now(),
				customer.getFullName(),
				"+84901234567",
				null);
		if (status != BookingStatus.PENDING_CONFIRMATION) {
			booking.changeStatus(status, Instant.now());
		}
		return bookingRepository.saveAndFlush(booking);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class FailingEmailConfiguration {

		@Bean
		@Primary
		NotificationEmailSender failingNotificationEmailSender() {
			return (recipientEmail, subject, message) -> {
				throw new IllegalStateException("Simulated email provider failure");
			};
		}
	}
}
