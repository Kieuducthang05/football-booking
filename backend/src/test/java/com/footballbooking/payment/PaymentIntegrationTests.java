package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.api.PaymentCallbackStatus;
import com.footballbooking.payment.application.PaymentSignatureService;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.Refund;
import com.footballbooking.payment.domain.RefundStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentIntegrationTests extends PostgresIntegrationTest {

	private static final BigDecimal BOOKING_TOTAL = new BigDecimal("150000.00");

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private PaymentRepository paymentRepository;

	@Autowired
	private RefundRepository refundRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository statusHistoryRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	@Autowired
	private PaymentSignatureService signatureService;

	private int bookingSequence;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		bookingSequence = 0;
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void createsOnlinePaymentFromBookingAmountAndEnforcesOwnershipAndSingleActivePayment()
			throws Exception {
		Fixture fixture = createFixture();
		Booking booking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(8, 0));
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String otherCustomerToken = tokenService.createAccessToken(fixture.otherCustomer());

		JsonNode created = createPayment(
				customerToken,
				booking.getId(),
				PaymentMethod.VNPAY,
				",\"amount\":1",
				201);

		assertThat(created.get("amount").decimalValue()).isEqualByComparingTo(BOOKING_TOTAL);
		assertThat(created.get("status").asText()).isEqualTo("PENDING");
		assertThat(created.get("provider").asText()).isEqualTo("VNPAY");
		assertThat(created.get("paymentUrl").asText())
				.contains("provider=VNPAY", "paymentReference=", "amount=150000.00");
		assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_PAYMENT);
		assertThat(statusHistoryRepository
				.findAllByBookingIdOrderByCreatedAtAscIdAsc(booking.getId()))
				.singleElement()
				.satisfies(change -> {
					assertThat(change.getOldStatus()).isEqualTo(BookingStatus.PENDING_CONFIRMATION);
					assertThat(change.getNewStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
				});

		createPayment(customerToken, booking.getId(), PaymentMethod.MOMO, "", 409);
		mockMvc.perform(get("/api/payments/{id}", created.get("id").asLong())
				.header("Authorization", bearer(otherCustomerToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(get("/api/payments")
				.header("Authorization", bearer(customerToken))
				.param("bookingId", booking.getId().toString()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].amount").value(150000.00));
		mockMvc.perform(post("/api/payments")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"bookingId\":%d,\"method\":\"CASH\"}".formatted(booking.getId())))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void verifiesAmountAndSignatureMakesPaidCallbackIdempotentAndKeepsPaidFinal()
			throws Exception {
		Fixture fixture = createFixture();
		Booking firstBooking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(8, 0));
		Booking secondBooking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(10, 0));
		String token = tokenService.createAccessToken(fixture.customer());
		JsonNode first = createPayment(token, firstBooking.getId(), PaymentMethod.VNPAY, "", 201);
		JsonNode second = createPayment(token, secondBooking.getId(), PaymentMethod.VNPAY, "", 201);

		PaymentCallbackRequest valid = callback(
				first.get("paymentReference").asText(),
				"VNPAY-TXN-0001",
				BOOKING_TOTAL,
				PaymentCallbackStatus.PAID,
				null);
		performCallback(PaymentProvider.VNPAY, valid, "not-a-valid-signature", 401)
				.andExpect(jsonPath("$.code").value("INVALID_PAYMENT_SIGNATURE"));

		PaymentCallbackRequest wrongAmount = callback(
				first.get("paymentReference").asText(),
				"VNPAY-TXN-0001",
				new BigDecimal("1.00"),
				PaymentCallbackStatus.PAID,
				null);
		performSignedCallback(PaymentProvider.VNPAY, wrongAmount, 409)
				.andExpect(jsonPath("$.code").value("PAYMENT_AMOUNT_MISMATCH"));
		assertThat(payment(first).getStatus()).isEqualTo(PaymentStatus.PENDING);
		assertThat(bookingRepository.findById(firstBooking.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_PAYMENT);

		performSignedCallback(PaymentProvider.VNPAY, valid, 200)
				.andExpect(jsonPath("$.status").value("PAID"))
				.andExpect(jsonPath("$.providerTransactionId").value("VNPAY-TXN-0001"));
		performSignedCallback(PaymentProvider.VNPAY, valid, 200)
				.andExpect(jsonPath("$.status").value("PAID"));
		assertThat(bookingRepository.findById(firstBooking.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_CONFIRMATION);

		PaymentCallbackRequest failedAfterPaid = callback(
				first.get("paymentReference").asText(),
				"VNPAY-TXN-0001",
				BOOKING_TOTAL,
				PaymentCallbackStatus.FAILED,
				"Late failure notice");
		performSignedCallback(PaymentProvider.VNPAY, failedAfterPaid, 200)
				.andExpect(jsonPath("$.status").value("PAID"));

		PaymentCallbackRequest reusedTransaction = callback(
				second.get("paymentReference").asText(),
				"VNPAY-TXN-0001",
				BOOKING_TOTAL,
				PaymentCallbackStatus.PAID,
				null);
		performSignedCallback(PaymentProvider.VNPAY, reusedTransaction, 409)
				.andExpect(jsonPath("$.code").value("PROVIDER_TRANSACTION_ALREADY_USED"));
		assertThat(payment(second).getStatus()).isEqualTo(PaymentStatus.PENDING);
	}

	@Test
	void recordsFailedCallbackAndAllowsAControlledRetry() throws Exception {
		Fixture fixture = createFixture();
		Booking booking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(8, 0));
		String token = tokenService.createAccessToken(fixture.customer());
		JsonNode first = createPayment(token, booking.getId(), PaymentMethod.MOMO, "", 201);
		PaymentCallbackRequest failed = callback(
				first.get("paymentReference").asText(),
				"MOMO-FAILED-0001",
				BOOKING_TOTAL,
				PaymentCallbackStatus.FAILED,
				"  Bank   declined  ");

		performSignedCallback(PaymentProvider.MOMO, failed, 200)
				.andExpect(jsonPath("$.status").value("FAILED"))
				.andExpect(jsonPath("$.failedReason").value("Bank declined"));
		performSignedCallback(PaymentProvider.MOMO, failed, 200)
				.andExpect(jsonPath("$.status").value("FAILED"));
		assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_PAYMENT);

		JsonNode retry = createPayment(token, booking.getId(), PaymentMethod.VNPAY, "", 201);
		assertThat(retry.get("status").asText()).isEqualTo("PENDING");
		assertThat(paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(booking.getId()))
				.extracting(Payment::getStatus)
				.containsExactly(PaymentStatus.PENDING, PaymentStatus.FAILED);
	}

	@Test
	void keepsPaidPaymentAndCreatesPendingRefundIntentWhenOwnerRejects()
			throws Exception {
		Fixture fixture = createFixture();
		Booking booking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(8, 0));
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String ownerToken = tokenService.createAccessToken(fixture.owner());
		JsonNode created = createPayment(
				customerToken, booking.getId(), PaymentMethod.BANK_TRANSFER, "", 201);
		PaymentCallbackRequest paid = callback(
				created.get("paymentReference").asText(),
				"BANK-TXN-0001",
				BOOKING_TOTAL,
				PaymentCallbackStatus.PAID,
				null);
		performSignedCallback(PaymentProvider.BANK_TRANSFER, paid, 200);

		mockMvc.perform(patch("/api/owner/bookings/{id}/reject", booking.getId())
				.header("Authorization", bearer(ownerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"reason\":\"Heavy rain\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJECTED"));

		Payment paidPayment = payment(created);
		assertThat(paidPayment.getStatus()).isEqualTo(PaymentStatus.PAID);
		assertThat(paidPayment.getRefundReference()).isNull();
		Refund refund = refundRepository
				.findAllByPaymentIdOrderByCreatedAtDescIdDesc(paidPayment.getId())
				.getFirst();
		assertThat(refund.getStatus()).isEqualTo(RefundStatus.REFUND_PENDING);
		assertThat(refund.getAttemptReference()).startsWith("RF-COMPAT-");
		assertThat(refund.getAmount()).isEqualByComparingTo(BOOKING_TOTAL);
		assertThat(refund.getReason()).isEqualTo("Heavy rain");
		assertThat(refund.getAcknowledgedAt()).isNull();
		mockMvc.perform(get("/api/owner/bookings/{id}/payments", booking.getId())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("PAID"))
				.andExpect(jsonPath("$[0].refunds[0].status").value("REFUND_PENDING"))
				.andExpect(jsonPath("$[0].refunds[0].amount").value(150000.00));
	}

	@Test
	void cancellationLeavesPaymentPendingAndLatePaidCreatesPendingRefundWithoutRevive()
			throws Exception {
		Fixture fixture = createFixture();
		Booking booking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(8, 0));
		String token = tokenService.createAccessToken(fixture.customer());
		JsonNode created = createPayment(token, booking.getId(), PaymentMethod.VNPAY, "", 201);

		mockMvc.perform(patch("/api/bookings/{id}/cancel", booking.getId())
				.header("Authorization", bearer(token)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		assertThat(payment(created).getStatus()).isEqualTo(PaymentStatus.PENDING);

		PaymentCallbackRequest latePaid = callback(
				created.get("paymentReference").asText(),
				"VNPAY-LATE-0001",
				BOOKING_TOTAL,
				PaymentCallbackStatus.PAID,
				null);
		performSignedCallback(PaymentProvider.VNPAY, latePaid, 200)
				.andExpect(jsonPath("$.status").value("PAID"))
				.andExpect(jsonPath("$.refunds[0].status").value("REFUND_PENDING"))
				.andExpect(jsonPath("$.refunds[0].attemptReference").isNotEmpty());
		assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.CANCELLED);
		assertThat(refundRepository.findAllByPaymentIdOrderByCreatedAtDescIdDesc(
				created.get("id").asLong()))
				.singleElement()
				.extracting(Refund::getStatus)
				.isEqualTo(RefundStatus.REFUND_PENDING);
	}

	@Test
	void ownerCanRecordCashPaidIdempotentlyAndForeignOwnerCannot() throws Exception {
		Fixture fixture = createFixture();
		Booking booking = createBooking(fixture.customer(), fixture.field(), LocalTime.of(8, 0));
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String ownerToken = tokenService.createAccessToken(fixture.owner());
		String foreignOwnerToken = tokenService.createAccessToken(fixture.foreignOwner());
		JsonNode created = createPayment(customerToken, booking.getId(), PaymentMethod.CASH, "", 201);

		assertThat(created.get("paymentUrl").isNull()).isTrue();
		assertThat(created.get("status").asText()).isEqualTo("UNPAID");
		assertThat(bookingRepository.findById(booking.getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_CONFIRMATION);
		mockMvc.perform(patch("/api/owner/payments/{id}/paid", created.get("id").asLong())
				.header("Authorization", bearer(foreignOwnerToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(patch("/api/owner/payments/{id}/paid", created.get("id").asLong())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PAID"));
		mockMvc.perform(patch("/api/owner/payments/{id}/paid", created.get("id").asLong())
				.header("Authorization", bearer(ownerToken)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PAID"));
	}

	private JsonNode createPayment(
			String token,
			Long bookingId,
			PaymentMethod method,
			String additionalProperties,
			int expectedStatus) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/payments")
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"bookingId":%d,"method":"%s"%s}
						""".formatted(bookingId, method, additionalProperties)))
				.andExpect(status().is(expectedStatus))
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}

	private org.springframework.test.web.servlet.ResultActions performSignedCallback(
			PaymentProvider provider,
			PaymentCallbackRequest request,
			int expectedStatus) throws Exception {
		return performCallback(provider, request, signatureService.sign(provider, request), expectedStatus);
	}

	private org.springframework.test.web.servlet.ResultActions performCallback(
			PaymentProvider provider,
			PaymentCallbackRequest request,
			String signature,
			int expectedStatus) throws Exception {
		return mockMvc.perform(post("/api/payments/callbacks/{provider}", provider)
				.header("X-Payment-Signature", signature)
				.contentType(MediaType.APPLICATION_JSON)
				.content(objectMapper.writeValueAsString(request)))
				.andExpect(status().is(expectedStatus));
	}

	private PaymentCallbackRequest callback(
			String paymentReference,
			String transactionId,
			BigDecimal amount,
			PaymentCallbackStatus status,
			String failureReason) {
		return new PaymentCallbackRequest(
				paymentReference,
				transactionId,
				amount,
				status,
				failureReason);
	}

	private Payment payment(JsonNode response) {
		return paymentRepository.findById(response.get("id").asLong()).orElseThrow();
	}

	private void cleanDatabase() {
		refundRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		statusHistoryRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private Fixture createFixture() {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User owner = createUser("owner-" + suffix + "@example.com", "Owner", UserRole.OWNER);
		User foreignOwner = createUser(
				"foreign-owner-" + suffix + "@example.com", "Foreign Owner", UserRole.OWNER);
		User customer = createUser(
				"customer-" + suffix + "@example.com", "Customer", UserRole.CUSTOMER);
		User otherCustomer = createUser(
				"other-" + suffix + "@example.com", "Other Customer", UserRole.CUSTOMER);
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				"Payment Stadium",
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				"+84901234567",
				StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"Payment Field",
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				null));
		return new Fixture(owner, foreignOwner, customer, otherCustomer, field);
	}

	private User createUser(String email, String name, UserRole role) {
		User user = User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				name);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private Booking createBooking(User customer, Field field, LocalTime startTime) {
		Booking booking = Booking.createLegacySnapshot(
				"BK-PAY-%04d".formatted(++bookingSequence),
				customer,
				field,
				LocalDate.now(ZoneOffset.UTC).plusDays(2),
				startTime,
				startTime.plusHours(1),
				BOOKING_TOTAL,
				BOOKING_TOTAL,
				Instant.now(),
				customer.getFullName(),
				"+84901234567",
				null);
		return bookingRepository.saveAndFlush(booking);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record Fixture(
			User owner,
			User foreignOwner,
			User customer,
			User otherCustomer,
			Field field) {
	}
}
