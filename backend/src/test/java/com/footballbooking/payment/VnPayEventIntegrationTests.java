package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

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
import com.footballbooking.payment.api.VnPayIpnResponse;
import com.footballbooking.payment.application.VnPayEventService;
import com.footballbooking.payment.application.PaymentAttemptService;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.ProviderEventEffectStatus;
import com.footballbooking.payment.domain.ProviderEventVerificationStatus;
import com.footballbooking.payment.infrastructure.PaymentAttemptRepository;
import com.footballbooking.payment.infrastructure.PaymentProviderEventRepository;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.ProviderEventEvidenceStore;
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
class VnPayEventIntegrationTests extends PostgresIntegrationTest {

	private static final String TEST_SECRET =
			"test-only-vnpay-signing-secret-at-least-32-bytes";
	private static final BigDecimal BOOKING_TOTAL = new BigDecimal("150000.00");

	@Autowired private MockMvc mockMvc;
	@Autowired private ObjectMapper objectMapper;
	@Autowired private VnPayEventService eventService;
	@Autowired private PaymentAttemptService attemptService;
	@Autowired private ProviderEventEvidenceStore evidenceStore;
	@Autowired private PaymentRepository paymentRepository;
	@Autowired private PaymentAttemptRepository attemptRepository;
	@Autowired private PaymentProviderEventRepository eventRepository;
	@Autowired private RefundRepository refundRepository;
	@Autowired private BookingRepository bookingRepository;
	@Autowired private BookingStatusHistoryRepository historyRepository;
	@Autowired private FieldRepository fieldRepository;
	@Autowired private StadiumRepository stadiumRepository;
	@Autowired private RefreshTokenRepository refreshTokenRepository;
	@Autowired private UserRepository userRepository;
	@Autowired private PasswordEncoder passwordEncoder;
	@Autowired private TokenService tokenService;
	@Autowired private JdbcTemplate jdbcTemplate;
	@Autowired private TransactionTemplate transactionTemplate;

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
	void createsImmutableAttemptAndRemovesGenericCallbackSurface() throws Exception {
		Fixture fixture = fixture();
		JsonNode created = createPayment(fixture);

		assertThat(created.get("paymentAttemptId").asText()).isNotBlank();
		assertThat(created.get("providerTransactionReference").asText()).startsWith("FB");
		assertThat(created.get("paymentUrl").asText())
				.startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?")
				.contains("vnp_Version=2.1.0", "vnp_Amount=15000000", "vnp_SecureHash=")
				.doesNotContain(TEST_SECRET);
		PaymentAttempt attempt = attemptRepository.findByAttemptId(
				java.util.UUID.fromString(created.get("paymentAttemptId").asText())).orElseThrow();
		assertThat(attempt.getMerchantTransactionReference())
				.isEqualTo(created.get("providerTransactionReference").asText());
		assertThatThrownBy(() -> jdbcTemplate.update(
				"UPDATE payment_attempts SET merchant_transaction_reference = ? WHERE id = ?",
				"FBREPLACEMENT",
				attempt.getId()))
				.isInstanceOf(DataAccessException.class)
				.hasMessageContaining("payment attempts are immutable");

		mockMvc.perform(post("/api/payments/callbacks/VNPAY")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{}"))
				.andExpect(status().isUnauthorized());
	}

	@ParameterizedTest
	@CsvSource({
			"vnp_TxnRef,101", "vnp_TransactionNo,129", "vnp_PayDate,15",
			"vnp_CurrCode,4", "vnp_ResponseCode,21", "vnp_TransactionStatus,21"
	})
	void malformedUnsignedFieldsAreRejectedAndRetainedWithoutDatabaseErrors(String field, int length)
			throws Exception {
		Map<String, String> payload = new LinkedHashMap<>(Map.of(
				"vnp_TxnRef", "FBTEST", "vnp_TransactionNo", "123456",
				"vnp_TmnCode", "TEST0001", "vnp_Amount", "15000000",
				"vnp_ResponseCode", "00", "vnp_TransactionStatus", "00"));
		payload.put(field, "X".repeat(length));

		performIpn(payload).andExpect(jsonPath("$.RspCode").value("97"));

		assertThat(eventRepository.findAll()).singleElement().satisfies(event -> {
			assertThat(event.getVerificationStatus()).isEqualTo(ProviderEventVerificationStatus.REJECTED);
			assertThat(event.getEffectStatus()).isEqualTo(ProviderEventEffectStatus.NOT_APPLICABLE);
		});
		String raw = jdbcTemplate.queryForObject(
				"SELECT redacted_payload FROM payment_provider_event_raw_evidence", String.class);
		assertThat(objectMapper.readTree(raw).get(field).asText()).isEqualTo(payload.get(field));
		assertThat(paymentRepository.count()).isZero();
		assertThat(bookingRepository.count()).isZero();
	}

	@Test
	void nulInProviderFieldsAndRawEvidenceDoesNotAbortRejectedReceipt() throws Exception {
		Map<String, String> payload = new LinkedHashMap<>(Map.of(
				"vnp_TxnRef", "FB\u0000TEST", "vnp_TransactionNo", "12\u000034",
				"vnp_TmnCode", "TEST0001", "vnp_Amount", "15000000",
				"vnp_CurrCode", "V\u0000D", "vnp_ResponseCode", "0\u00000",
				"vnp_TransactionStatus", "0\u00000", "vnp_PayDate", "20\u000026"));
		payload.put("vnp_note\u0000", "raw\u0000\t\bvalue");

		// HTTP firewall rejects NUL before MVC; exercise persistence directly
		// without weakening that independent HTTP boundary.
		assertThat(eventService.processIpn(payload).responseCode()).isEqualTo("97");

		assertThat(eventRepository.findAll()).singleElement().satisfies(event -> {
			assertThat(event.getVerificationStatus()).isEqualTo(ProviderEventVerificationStatus.REJECTED);
			assertThat(event.getMerchantTransactionReference()).isNull();
			assertThat(event.getProviderTransactionId()).isNull();
		});
		String raw = jdbcTemplate.queryForObject(
				"SELECT redacted_payload FROM payment_provider_event_raw_evidence", String.class);
		assertThat(objectMapper.readTree(raw).get("vnp_note\u0000").asText())
				.isEqualTo(payload.get("vnp_note\u0000"));
		assertThat(paymentRepository.count()).isZero();
	}

	@Test
	void httpFirewallRejectsNulParametersWithBadRequestAndNoEvidenceWrite() throws Exception {
		mockMvc.perform(get("/api/payments/vnpay/ipn").param("vnp_note\u0000", "private-value"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST_PARAMETER"));
		assertThat(eventRepository.count()).isZero();
		assertThat(paymentRepository.count()).isZero();
	}

	@Test
	void verifiedLegacySuccessRemainsDurablePendingAndCannotBypassNormalFlow()
			throws Exception {
		Fixture fixture = fixture();
		JsonNode created = createPayment(fixture);
		Map<String, String> event = signedObservation(
				created.get("providerTransactionReference").asText(),
				"900001",
				"15000000",
				"VND",
				"00",
				"00",
				"TEST0001");

		performIpn(event)
				.andExpect(jsonPath("$.RspCode").value("99"));
		performIpn(event)
				.andExpect(jsonPath("$.RspCode").value("99"));

		Payment payment = paymentRepository.findById(created.get("id").asLong()).orElseThrow();
		assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
		assertThat(payment.getProviderTransactionId()).isNull();
		assertThat(bookingRepository.findById(fixture.booking().getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_CONFIRMATION);
		assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(
				fixture.booking().getId())).isEmpty();
		assertThat(eventRepository.findAll()).singleElement().satisfies(providerEvent -> {
			assertThat(providerEvent.getVerificationStatus())
					.isEqualTo(ProviderEventVerificationStatus.VERIFIED);
			assertThat(providerEvent.getEffectStatus())
					.isEqualTo(ProviderEventEffectStatus.PENDING_S2_03);
			assertThat(providerEvent.getReceiptCount()).isEqualTo(2);
		});
		String raw = jdbcTemplate.queryForObject(
				"SELECT redacted_payload FROM payment_provider_event_raw_evidence",
				String.class);
		assertThat(raw).contains("[REDACTED]").doesNotContain(TEST_SECRET).doesNotContain("TEST0001");
	}

	@Test
	void paymentReadsReuseAttemptAndNewAttemptGetsDifferentIdentity() throws Exception {
		Fixture fixture = fixture();
		JsonNode created = createPayment(fixture);
		String token = tokenService.createAccessToken(fixture.customer());
		mockMvc.perform(get("/api/payments/{id}", created.get("id").asLong())
				.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.paymentAttemptId").value(created.get("paymentAttemptId").asText()))
				.andExpect(jsonPath("$.providerTransactionReference")
						.value(created.get("providerTransactionReference").asText()))
				.andExpect(jsonPath("$.paymentUrl").value(created.get("paymentUrl").asText()));
		assertThat(attemptRepository.count()).isEqualTo(1);
		// Exercise the foundation; public retry orchestration is a downstream task.
		PaymentAttempt next = transactionTemplate.execute(status -> attemptService.createInitialAttempt(
				paymentRepository.findById(created.get("id").asLong()).orElseThrow(), "127.0.0.1"));
		assertThat(next.getAttemptId().toString()).isNotEqualTo(created.get("paymentAttemptId").asText());
		assertThat(next.getMerchantTransactionReference())
				.isNotEqualTo(created.get("providerTransactionReference").asText());
		assertThat(attemptRepository.count()).isEqualTo(2);
	}

	@Test
	void paymentAuthorityOwnershipAndUnavailableMethodsRemainEnforced() throws Exception {
		Fixture fixture = fixture();
		String token = tokenService.createAccessToken(fixture.customer());
		User outsider = createUser("outside-" + System.nanoTime() + "@example.com", "Outside", UserRole.CUSTOMER);
		String outsiderToken = tokenService.createAccessToken(outsider);
		for (String method : List.of("CASH", "MOMO", "BANK_TRANSFER")) {
			mockMvc.perform(post("/api/payments")
					.header("Authorization", "Bearer " + token)
					.contentType(MediaType.APPLICATION_JSON)
					.content("{\"bookingId\":" + fixture.booking().getId() + ",\"method\":\"" + method + "\"}"))
					.andExpect(status().is(method.equals("CASH") ? 403 : 409));
		}
		assertThat(paymentRepository.count()).isZero();
		mockMvc.perform(post("/api/payments")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"bookingId\":" + fixture.booking().getId() + ",\"method\":\"VNPAY\",\"amount\":1}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.amount").value(150000));
		Payment payment = paymentRepository.findAll().getFirst();
		mockMvc.perform(get("/api/payments/{id}", payment.getId())
				.header("Authorization", "Bearer " + outsiderToken))
				.andExpect(status().isNotFound());
		mockMvc.perform(post("/api/payments")
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"bookingId\":" + fixture.booking().getId() + ",\"method\":\"VNPAY\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_ALREADY_IN_PROGRESS"));
		assertThat(paymentRepository.count()).isEqualTo(1);
		assertThat(attemptRepository.count()).isEqualTo(1);
	}

	@Test
	void invalidDeliveryCannotClaimIdentityOfLaterAuthenticObservation() throws Exception {
		JsonNode created = createPayment(fixture());
		Map<String, String> valid = signedObservation(created.get("providerTransactionReference").asText(),
				"900040", "15000000", "VND", "00", "00", "TEST0001");
		Map<String, String> invalid = new LinkedHashMap<>(valid);
		invalid.put("vnp_SecureHash", "0".repeat(128));
		performIpn(invalid).andExpect(jsonPath("$.RspCode").value("97"));
		performIpn(valid).andExpect(jsonPath("$.RspCode").value("99"));
		assertThat(eventRepository.findAll()).extracting(event -> event.getVerificationStatus())
				.containsExactlyInAnyOrder(ProviderEventVerificationStatus.REJECTED,
						ProviderEventVerificationStatus.VERIFIED);
	}

	@Test
	void checkoutWithoutIpnAndSignedUnknownPayloadDoNotBecomeSuccess() throws Exception {
		JsonNode created = createPayment(fixture());
		assertThat(attemptRepository.count()).isEqualTo(1);
		assertThat(eventRepository.count()).isZero();
		assertThat(paymentRepository.findById(created.get("id").asLong()).orElseThrow().getStatus())
				.isEqualTo(PaymentStatus.PENDING);
		performIpn(signedObservation(created.get("providerTransactionReference").asText(),
				"900041", "not-a-number", "VND", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("99"));
		assertThat(eventRepository.findAll()).singleElement().satisfies(event -> {
			assertThat(event.getVerificationStatus()).isEqualTo(ProviderEventVerificationStatus.REJECTED);
			assertThat(event.getEffectStatus()).isEqualTo(ProviderEventEffectStatus.NOT_APPLICABLE);
		});
		assertThat(paymentRepository.findById(created.get("id").asLong()).orElseThrow().getStatus())
				.isEqualTo(PaymentStatus.PENDING);
	}

	@Test
	void mismatchMatrixAndBrowserReturnTamperingNeverMutatePaymentOrBooking() throws Exception {
		Fixture fixture = fixture();
		JsonNode created = createPayment(fixture);
		String reference = created.get("providerTransactionReference").asText();

		Map<String, String> invalidSignature = signedObservation(
				reference, "900010", "15000000", "VND", "00", "00", "TEST0001");
		invalidSignature.put("vnp_Amount", "1");
		performIpn(invalidSignature).andExpect(jsonPath("$.RspCode").value("97"));
		performIpn(signedObservation(reference, "900011", "15000100", "VND", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("04"));
		performIpn(signedObservation(reference, "900012", "15000000", "USD", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("99"));
		performIpn(signedObservation(reference, "900013", "15000000", "VND", "00", "00", "OTHER001"))
				.andExpect(jsonPath("$.RspCode").value("99"));
		performIpn(signedObservation("UNKNOWNREF", "900014", "15000000", "VND", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("01"));

		Map<String, String> tamperedReturn = signedObservation(
				reference, "900015", "15000000", "VND", "00", "00", "TEST0001");
		tamperedReturn.put("vnp_TransactionStatus", "02");
		performReturn(tamperedReturn)
				.andExpect(jsonPath("$.signatureValid").value(false))
				.andExpect(jsonPath("$.reportedResult").value("UNKNOWN"));
		performReturn(signedObservation(
				reference, "900016", "15000100", "VND", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.signatureValid").value(true))
				.andExpect(jsonPath("$.referenceRecognized").value(true))
				.andExpect(jsonPath("$.reportedResult").value("UNKNOWN"));

		Payment payment = paymentRepository.findById(created.get("id").asLong()).orElseThrow();
		assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
		assertThat(payment.getProviderTransactionId()).isNull();
		assertThat(bookingRepository.findById(fixture.booking().getId()).orElseThrow().getStatus())
				.isEqualTo(BookingStatus.PENDING_CONFIRMATION);
		assertThat(eventRepository.count()).isEqualTo(5);
	}

	@Test
	void concurrentDuplicateGetsOneClaimAndDifferentLaterObservationIsPreserved() throws Exception {
		Fixture fixture = fixture();
		JsonNode created = createPayment(fixture);
		String reference = created.get("providerTransactionReference").asText();
		Map<String, String> success = signedObservation(
				reference, "900020", "15000000", "VND", "00", "00", "TEST0001");
		CountDownLatch start = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			Future<VnPayIpnResponse> first = executor.submit(() -> {
				start.await();
				return eventService.processIpn(success);
			});
			Future<VnPayIpnResponse> second = executor.submit(() -> {
				start.await();
				return eventService.processIpn(success);
			});
			start.countDown();
			assertThat(List.of(first.get().responseCode(), second.get().responseCode()))
					.containsExactlyInAnyOrder("99", "99");
		}

		Map<String, String> laterNonSuccess = signedObservation(
				reference, "900020", "15000000", "VND", "24", "02", "TEST0001");
		assertThat(eventService.processIpn(laterNonSuccess).responseCode()).isEqualTo("00");

		assertThat(eventRepository.count()).isEqualTo(2);
		assertThat(paymentRepository.findById(created.get("id").asLong()).orElseThrow().getStatus())
				.isEqualTo(PaymentStatus.PENDING);
	}

	@Test
	void staleNegativeObservationCannotDowngradePaidAndRawEvidencePurgesWithoutDeletingEvent()
			throws Exception {
		Fixture fixture = fixture();
		JsonNode created = createPayment(fixture);
		Payment payment = paymentRepository.findById(created.get("id").asLong()).orElseThrow();
		payment.markPaid("900030", Instant.now());
		paymentRepository.saveAndFlush(payment);
		Map<String, String> stale = signedObservation(
				created.get("providerTransactionReference").asText(),
				"900030", "15000000", "VND", "24", "02", "TEST0001");

		assertThat(eventService.processIpn(stale).responseCode()).isEqualTo("00");
		assertThat(paymentRepository.findById(payment.getId()).orElseThrow().getStatus())
				.isEqualTo(PaymentStatus.PAID);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT count(*) FROM payment_provider_event_raw_evidence", Integer.class)).isEqualTo(1);
		Instant purgeAfter = jdbcTemplate.queryForObject(
				"SELECT purge_after FROM payment_provider_event_raw_evidence", java.sql.Timestamp.class).toInstant();
		assertThat(evidenceStore.purgeExpiredRawEvidence(purgeAfter.minusSeconds(1))).isZero();
		assertThat(evidenceStore.purgeExpiredRawEvidence(purgeAfter)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject(
				"SELECT count(*) FROM payment_provider_event_raw_evidence", Integer.class)).isZero();
		assertThat(eventRepository.count()).isEqualTo(1);
	}

	private JsonNode createPayment(Fixture fixture) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/payments")
				.header("Authorization", "Bearer " + tokenService.createAccessToken(fixture.customer()))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"bookingId\":" + fixture.booking().getId() + ",\"method\":\"VNPAY\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		return objectMapper.readTree(result.getResponse().getContentAsString());
	}

	private org.springframework.test.web.servlet.ResultActions performIpn(Map<String, String> values)
			throws Exception {
		var request = get("/api/payments/vnpay/ipn");
		values.forEach(request::param);
		return mockMvc.perform(request).andExpect(status().isOk());
	}

	private org.springframework.test.web.servlet.ResultActions performReturn(Map<String, String> values)
			throws Exception {
		var request = get("/api/payments/vnpay/return");
		values.forEach(request::param);
		return mockMvc.perform(request).andExpect(status().isOk());
	}

	private Map<String, String> signedObservation(
			String reference,
			String transactionNo,
			String amount,
			String currency,
			String responseCode,
			String transactionStatus,
			String tmnCode) {
		Map<String, String> values = new LinkedHashMap<>();
		values.put("vnp_TmnCode", tmnCode);
		values.put("vnp_TxnRef", reference);
		values.put("vnp_Amount", amount);
		values.put("vnp_CurrCode", currency);
		values.put("vnp_TransactionNo", transactionNo);
		values.put("vnp_ResponseCode", responseCode);
		values.put("vnp_TransactionStatus", transactionStatus);
		values.put("vnp_PayDate", "20260928103000");
		String canonical = new TreeMap<>(values).entrySet().stream()
				.map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8)
						+ "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
				.collect(Collectors.joining("&"));
		values.put("vnp_SecureHash", hmac(canonical));
		return values;
	}

	private String hmac(String canonical) {
		try {
			Mac mac = Mac.getInstance("HmacSHA512");
			mac.init(new SecretKeySpec(TEST_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
			return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
		}
		catch (GeneralSecurityException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private Fixture fixture() {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User owner = createUser("owner-" + suffix + "@example.com", "Owner", UserRole.OWNER);
		User customer = createUser("customer-" + suffix + "@example.com", "Customer", UserRole.CUSTOMER);
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner, "VNPay Stadium", null, "123 Nguyen Hue", "Ben Nghe", "District 1",
				"Ho Chi Minh City", "+84901234567", StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium, "VNPay Field", FieldType.FIVE_A_SIDE, "Natural grass", null));
		Booking booking = Booking.createLegacySnapshot(
				"BK-VNP-%04d".formatted(++bookingSequence),
				customer,
				field,
				LocalDate.now(ZoneOffset.UTC).plusDays(2),
				LocalTime.of(8, 0),
				LocalTime.of(9, 0),
				BOOKING_TOTAL,
				BOOKING_TOTAL,
				Instant.now(),
				customer.getFullName(),
				"+84901234567",
				null);
		return new Fixture(customer, bookingRepository.saveAndFlush(booking));
	}

	private User createUser(String email, String name, UserRole role) {
		User user = User.createCustomer(email, null, passwordEncoder.encode("StrongPass123"), name);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

	private void cleanDatabase() {
		jdbcTemplate.update("DELETE FROM payment_provider_event_raw_evidence");
		eventRepository.deleteAllInBatch();
		attemptRepository.deleteAllInBatch();
		refundRepository.deleteAllInBatch();
		paymentRepository.deleteAllInBatch();
		historyRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private record Fixture(User customer, Booking booking) {
	}
}
