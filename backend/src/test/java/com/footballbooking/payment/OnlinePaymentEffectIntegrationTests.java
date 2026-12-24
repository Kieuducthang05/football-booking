package com.footballbooking.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
import com.footballbooking.payment.application.OnlinePaymentEffectService;
import com.footballbooking.payment.application.OnlinePaymentEffectRetryJob;
import com.footballbooking.payment.application.VnPayObservationService;
import com.footballbooking.booking.domain.*;
import com.footballbooking.occupancy.domain.*;
import com.footballbooking.occupancy.infrastructure.*;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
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
class OnlinePaymentEffectIntegrationTests extends PostgresIntegrationTest {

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

    @Autowired private VnPayObservationService observations;
    @Autowired private OnlinePaymentEffectService effects;
    @Autowired private OnlinePaymentEffectRetryJob retryJob;
    @Autowired private FieldSlotPlanRepository plans;
    @Autowired private FieldOccupancyDayRepository days;
    @Autowired private FieldSlotOccupancyRepository occupancies;
    @Autowired private OccupancySourceGenerationRepository generations;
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
	void signedReturnBeforeAndAfterIpnOnlyDisplaysTheObservation() throws Exception {
		Fixture fixture = createBookingThroughApi();
		String authorization = "Bearer " + tokenService.createAccessToken(fixture.customer());
		// A booking created by the customer API already has a creation history row.
		long bookingId = fixture.booking().getId();
		var initialHistory = historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId);
		assertThat(initialHistory).hasSize(1);
		JsonNode payment = createPayment(fixture);
		var event = success(payment);
		String occupancy = occupancySnapshot();
		performReturn(event).andExpect(jsonPath("$.reportedResult").value("SUCCESS"));
		assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId)).hasSize(1);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isZero();
		mockMvc.perform(get("/api/bookings/{id}", fixture.booking().getId()).header("Authorization", authorization))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
				.andExpect(jsonPath("$.paymentSummary.status").value("PENDING"));
		assertThat(eventRepository.count()).isZero();
		performIpn(event).andExpect(jsonPath("$.RspCode").value("00"));
		performReturn(event).andExpect(jsonPath("$.reportedResult").value("SUCCESS"));
		performIpn(event).andExpect(jsonPath("$.RspCode").value("02"));
		assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(bookingId))
				.extracting(row -> row.getSource())
				.containsExactly(initialHistory.getFirst().getSource(), BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isOne();
		mockMvc.perform(get("/api/bookings/{id}", fixture.booking().getId()).header("Authorization", authorization))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.paymentSummary.status").value("PAID"))
				.andExpect(jsonPath("$.paymentSummary.amount").value(150000));
		assertThat(eventRepository.findAll()).singleElement().satisfies(observation -> {
			assertThat(observation.getReceiptCount()).isEqualTo(2);
			assertThat(observation.getEffectStatus()).isEqualTo(ProviderEventEffectStatus.APPLIED);
		});
		assertThat(paymentRepository.count()).isOne();
		assertThat(attemptRepository.count()).isOne();
		assertThat(occupancySnapshot()).isEqualTo(occupancy);
	}

	@Test
	void signedNonSuccessAndIndeterminateObservationsCannotAuthorizeConfirmation() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		String reference = payment.get("providerTransactionReference").asText();
		String occupancy = occupancySnapshot();
		for (var codes : List.of(List.of("24", "02"), List.of("00", "02"), List.of("24", "00"), List.of("ZZ", "ZZ"))) {
			var event = signedObservation(reference, "900091", "15000000", "VND", codes.get(0), codes.get(1), "TEST0001");
			performReturn(event).andExpect(jsonPath("$.reportedResult").value("NON_SUCCESS"));
			performIpn(event).andExpect(jsonPath("$.RspCode").value("00"));
			assertPending(fixture, payment);
		}
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM payment_provider_events
				WHERE signature_verified AND verification_status = 'VERIFIED'
				AND normalized_result = 'NON_SUCCESS' AND effect_status = 'NOT_APPLICABLE'
				""", Integer.class)).isEqualTo(4);
		var malformed = signedObservation(reference, "900092", "invalid", "VND", "00", "00", "TEST0001");
		performReturn(malformed).andExpect(jsonPath("$.reportedResult").value("UNKNOWN"));
		performIpn(malformed).andExpect(jsonPath("$.RspCode").value("99"));
		assertThat(jdbcTemplate.queryForObject("""
				SELECT count(*) FROM payment_provider_events
				WHERE signature_verified AND verification_status = 'REJECTED'
				AND normalized_result = 'UNKNOWN' AND rejection_reason = 'MALFORMED_PAYLOAD'
				""", Integer.class)).isOne();
		assertPending(fixture, payment);
		assertThat(attemptRepository.count()).isOne();
		assertThat(occupancySnapshot()).isEqualTo(occupancy);
	}

	@Test
	void signedIpnAtomicallyConfirmsAndSequentialDuplicateDoesNotRepublish() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		String occupancyBefore = occupancySnapshot();
		var event = success(payment);
		performIpn(event).andExpect(jsonPath("$.RspCode").value("00"));
		assertCompleted(fixture, payment, 1);
		performIpn(event).andExpect(jsonPath("$.RspCode").value("02"));
		assertCompleted(fixture, payment, 1);
		assertThat(eventRepository.findAll().getFirst().getReceiptCount()).isEqualTo(2);
		assertThat(occupancySnapshot()).isEqualTo(occupancyBefore);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM occupancy_source_generations", Integer.class)).isEqualTo(1);
	}

	@Test
	void concurrentExactIpnReceiptsUseIndependentDatabaseTransactions() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		assertThat(race(success(payment), success(payment))).containsExactlyInAnyOrder("00", "02");
		assertCompleted(fixture, payment, 1);
		assertThat(eventRepository.findAll().getFirst().getReceiptCount()).isEqualTo(2);
	}

	@Test
	void distinctSuccessObservationsRetainEvidenceWithoutSecondEffect() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		assertThat(eventService.processIpn(success(payment)).responseCode()).isEqualTo("00");
		assertThat(eventService.processIpn(distinctSuccess(payment)).responseCode()).isEqualTo("02");
		assertCompleted(fixture, payment, 2);
		assertThat(eventRepository.findAll()).extracting(e -> e.getEffectStatus())
				.containsExactlyInAnyOrder(ProviderEventEffectStatus.APPLIED, ProviderEventEffectStatus.ALREADY_APPLIED);
		assertThat(jdbcTemplate.queryForObject("SELECT count(DISTINCT applied_event_id) FROM payment_provider_events", Integer.class)).isEqualTo(1);
	}

	@Test
	void concurrentDistinctSuccessObservationsSerializeOnePaymentEffect() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		assertThat(race(success(payment), distinctSuccess(payment))).containsExactlyInAnyOrder("00", "02");
		assertCompleted(fixture, payment, 2);
	}

	@Test
	void concurrentRetryAndIpnDeliveryCompleteOnce() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		UUID id = observations.recordIpn(success(payment)).eventId();
		try (var executor = Executors.newFixedThreadPool(2)) {
			CountDownLatch start = new CountDownLatch(1);
			var first = executor.submit(() -> { start.await(); return effects.apply(id); });
			var second = executor.submit(() -> { start.await(); return eventService.processIpn(success(payment)); });
			start.countDown();
			assertThat(first.get(30, TimeUnit.SECONDS)).isIn(OnlinePaymentEffectService.Outcome.APPLIED, OnlinePaymentEffectService.Outcome.ALREADY_APPLIED);
			assertThat(second.get(30, TimeUnit.SECONDS).responseCode()).isIn("00", "02");
		}
		assertCompleted(fixture, payment, 1);
	}

	@Test
	void invalidSignatureAndAdapterMismatchMatrixCannotMutateBusinessState() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		String reference = payment.get("providerTransactionReference").asText();
		var forged = success(payment);
		forged.put("vnp_SecureHash", "0".repeat(128));
		performIpn(forged).andExpect(jsonPath("$.RspCode").value("97"));
		performIpn(signedObservation(reference, "900011", "15000100", "VND", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("04"));
		performIpn(signedObservation(reference, "900012", "15000000", "USD", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("99"));
		performIpn(signedObservation(reference, "900013", "15000000", "VND", "00", "00", "OTHER001"))
				.andExpect(jsonPath("$.RspCode").value("99"));
		performIpn(signedObservation("UNKNOWN", "900014", "15000000", "VND", "00", "00", "TEST0001"))
				.andExpect(jsonPath("$.RspCode").value("01"));
		assertPending(fixture, payment);
		assertThat(eventRepository.count()).isEqualTo(5);
		for (var event : eventRepository.findAll()) {
			assertThat(effects.apply(event.getEventId())).isEqualTo(OnlinePaymentEffectService.Outcome.NOT_APPLICABLE);
		}
	}

	@Test
	void trustedPersistedBoundaryDefensivelyRejectsIdentityAndMoneyMismatch() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		UUID original = observations.recordIpn(success(payment)).eventId();
		// Controlled stored-evidence fixtures exercise the second boundary, not a runtime trust seam.
		for (String assignment : List.of("merchant_transaction_reference = 'WRONG'",
				"merchant_account_fingerprint = repeat('b',64)", "amount = 150001", "currency = 'USD'",
				"provider_transaction_id = '0'")) {
			UUID id = cloneEvidence(original, assignment);
			assertThatThrownBy(() -> effects.apply(id)).isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
			assertPending(fixture, payment);
		}
		Fixture other = fixture();
		JsonNode otherPayment = createPayment(other);
		long otherAttempt = attemptRepository.findAll().stream().filter(a -> a.getMerchantTransactionReference()
				.equals(otherPayment.get("providerTransactionReference").asText())).findFirst().orElseThrow().getId();
		UUID mismatch = cloneEvidence(original, "attempt_id = " + otherAttempt);
		assertThatThrownBy(() -> effects.apply(mismatch)).isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
		assertPending(fixture, payment);
	}

	@Test
	void persistedPaymentProviderMismatchFailsClosed() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		UUID id = observations.recordIpn(success(payment)).eventId();
		jdbcTemplate.update("UPDATE payments SET method = 'MOMO', provider = 'MOMO' WHERE id = ?", payment.get("id").asLong());
		assertThatThrownBy(() -> effects.apply(id)).isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
		assertPending(fixture, payment);
	}

	@Test
	void bookingFinancialSnapshotMustMatchAuthoritativePayment() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		// Isolated inconsistent obligation: attempt, payment and signed amount agree, booking does not.
		jdbcTemplate.execute("ALTER TABLE payment_attempts DISABLE TRIGGER trg_payment_attempts_immutable");
		try {
			jdbcTemplate.update("UPDATE payments SET amount = 149999 WHERE id = ?", payment.get("id").asLong());
			jdbcTemplate.update("UPDATE payment_attempts SET expected_amount = 149999 WHERE payment_id = ?", payment.get("id").asLong());
		} finally { jdbcTemplate.execute("ALTER TABLE payment_attempts ENABLE TRIGGER trg_payment_attempts_immutable"); }
		UUID id = observations.recordIpn(signedObservation(payment.get("providerTransactionReference").asText(),
				"900001", "14999900", "VND", "00", "00", "TEST0001")).eventId();
		assertThat(eventRepository.findById(id).orElseThrow().getVerificationStatus()).isEqualTo(ProviderEventVerificationStatus.VERIFIED);
		assertThatThrownBy(() -> effects.apply(id)).isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
		assertPending(fixture, payment);
	}

	@Test
	void negativeObservationAfterPaidRetainsEvidenceAndCannotUndoConfirmation() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		eventService.processIpn(success(payment));
		var negative = signedObservation(payment.get("providerTransactionReference").asText(), "900001",
				"15000000", "VND", "24", "02", "TEST0001");
		assertThat(eventService.processIpn(negative).responseCode()).isEqualTo("00");
		assertCompleted(fixture, payment, 2);
	}

	@Test
	void ineligiblePaymentLifecycleAndMissingPolicySnapshotCannotUseNormalSuccess() throws Exception {
		for (String state : List.of("FAILED", "NEEDS_REVIEW", "MISSING_POLICY")) {
			Fixture fixture = fixture(!state.equals("MISSING_POLICY"));
			JsonNode payment = createPayment(fixture);
			UUID id = observations.recordIpn(success(payment)).eventId();
			if (!state.equals("MISSING_POLICY")) jdbcTemplate.update("UPDATE payments SET status = ? WHERE id = ?", state, payment.get("id").asLong());
			assertThatThrownBy(() -> effects.apply(id)).isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
			assertThat(bookingRepository.findById(fixture.booking().getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
			assertThat(eventRepository.findById(id).orElseThrow().getEffectStatus()).isEqualTo(ProviderEventEffectStatus.PENDING_S2_03);
		}
		assertThat(historyRepository.count()).isZero();
	}

	@Test
	void historyFailureRollsBackPaymentBookingHistoryAndCompletionThenDuplicateRetries() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		failOn("booking_status_history", "INSERT", "TRUE");
		try {
			performIpn(success(payment)).andExpect(jsonPath("$.RspCode").value("99"));
			assertPending(fixture, payment);
			assertThat(eventRepository.findAll()).singleElement().satisfies(e -> assertThat(e.getEffectStatus()).isEqualTo(ProviderEventEffectStatus.PENDING_S2_03));
			assertThat(jdbcTemplate.queryForObject("SELECT effect_failure_code FROM payment_provider_events", String.class)).isEqualTo("ONLINE_EFFECT_TRANSACTION_FAILED");
		} finally { dropFailure("booking_status_history"); }
		performIpn(success(payment)).andExpect(jsonPath("$.RspCode").value("00"));
		assertCompleted(fixture, payment, 1);
		assertThat(eventRepository.findAll().getFirst().getReceiptCount()).isEqualTo(2);
	}

	@Test
	void eventFinalizationFailureRollsBackSynchronousNotificationsAndJobRecovers() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		String occupancyBefore = occupancySnapshot();
		failOn("payment_provider_events", "UPDATE", "NEW.effect_status = 'APPLIED'");
		try {
			assertThat(eventService.processIpn(success(payment)).responseCode()).isEqualTo("99");
			assertPending(fixture, payment);
			assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notifications", Integer.class)).isZero();
			assertThat(occupancySnapshot()).isEqualTo(occupancyBefore);
		} finally { dropFailure("payment_provider_events"); }
		jdbcTemplate.update("UPDATE payment_provider_events SET last_effect_attempt_at = now() - interval '2 minutes'");
		retryJob.retryPending();
		retryJob.retryPending();
		assertCompleted(fixture, payment, 1);
	}

	@Test
	void lateSuccessForTerminalAndLegacyBookingsNeverRevivesOrRefunds() throws Exception {
		for (BookingStatus status : List.of(BookingStatus.CANCELLED, BookingStatus.EXPIRED,
				BookingStatus.COMPLETED, BookingStatus.PENDING_CONFIRMATION, BookingStatus.REJECTED)) {
			Fixture fixture = fixture();
			JsonNode payment = createPayment(fixture);
			// Isolated inconsistent/terminal fixtures; deliberately do not implement downstream release.
			jdbcTemplate.execute("ALTER TABLE bookings DISABLE TRIGGER USER");
			try { jdbcTemplate.update("UPDATE bookings SET status = ? WHERE id = ?", status.name(), fixture.booking().getId()); }
			finally { jdbcTemplate.execute("ALTER TABLE bookings ENABLE TRIGGER USER"); }
			assertThat(eventService.processIpn(success(payment)).responseCode()).isEqualTo("99");
			assertThat(paymentRepository.findById(payment.get("id").asLong()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.PENDING);
			assertThat(bookingRepository.findById(fixture.booking().getId()).orElseThrow().getStatus()).isEqualTo(status);
		}
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isZero();
		assertThat(refundRepository.count()).isZero();
		assertThat(eventRepository.count()).isEqualTo(5);
	}

	@Test
	void splitStateMissingAndReleasedOccupancyFailClosed() throws Exception {
		for (String mutation : List.of("PAID", "CONFIRMED", "MISSING", "RELEASED")) {
			Fixture fixture = fixture();
			JsonNode payment = createPayment(fixture);
			UUID id = observations.recordIpn(success(payment)).eventId();
			jdbcTemplate.execute("ALTER TABLE bookings DISABLE TRIGGER USER");
			jdbcTemplate.execute("ALTER TABLE field_slot_occupancies DISABLE TRIGGER USER");
			try {
				switch (mutation) {
					case "PAID" -> jdbcTemplate.update("UPDATE payments SET status = 'PAID', provider_transaction_id = '900001', paid_at = now() WHERE id = ?", payment.get("id").asLong());
					case "CONFIRMED" -> jdbcTemplate.update("UPDATE bookings SET status = 'CONFIRMED' WHERE id = ?", fixture.booking().getId());
					case "MISSING" -> jdbcTemplate.update("UPDATE bookings SET occupancy_id = NULL, occupancy_source_id = NULL, occupancy_source_type = NULL WHERE id = ?", fixture.booking().getId());
					// Deterministic valid release shape; host JVM and container wall clocks can differ.
					case "RELEASED" -> jdbcTemplate.update("UPDATE field_slot_occupancies SET released_at = created_at + interval '1 second', released_actor_type = 'SYSTEM', release_reason = 'test', release_correlation_id = ? WHERE id = ?", UUID.randomUUID(), fixture.booking().getOccupancyReference().getOccupancyId());
				}
			} finally {
				jdbcTemplate.execute("ALTER TABLE bookings ENABLE TRIGGER USER");
				jdbcTemplate.execute("ALTER TABLE field_slot_occupancies ENABLE TRIGGER USER");
			}
			assertThatThrownBy(() -> effects.apply(id)).isInstanceOf(com.footballbooking.common.exception.BusinessException.class);
			assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(fixture.booking().getId())).isEmpty();
		}
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isZero();
	}

	@Test
	void returnIsDisplayOnlyAndPublicCustomerOwnerCannotInjectPaidOrConfirmation() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		performReturn(success(payment)).andExpect(jsonPath("$.reportedResult").value("SUCCESS"));
		assertThat(eventRepository.count()).isZero();
		assertPending(fixture, payment);
		String customerToken = tokenService.createAccessToken(fixture.customer());
		mockMvc.perform(post("/api/payments/callbacks/VNPAY").contentType(MediaType.APPLICATION_JSON)
				.content("{\"status\":\"PAID\"}")).andExpect(status().isUnauthorized());
		mockMvc.perform(patch("/api/owner/payments/{id}/paid", payment.get("id").asLong())
				.header("Authorization", "Bearer " + customerToken)).andExpect(status().isForbidden());
		String ownerToken = transactionTemplate.execute(s -> tokenService.createAccessToken(
				bookingRepository.findById(fixture.booking().getId()).orElseThrow().getField().getStadium().getOwner()));
		mockMvc.perform(patch("/api/owner/bookings/{id}/confirm", fixture.booking().getId())
				.header("Authorization", "Bearer " + ownerToken)).andExpect(status().isConflict());
		mockMvc.perform(patch("/api/owner/payments/{id}/paid", payment.get("id").asLong())
				.header("Authorization", "Bearer " + ownerToken)).andExpect(status().isConflict());
		assertPending(fixture, payment);
	}

	@Test
	void differentProviderTransactionAfterCompletionIsNotCalledDuplicateSuccess() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		eventService.processIpn(success(payment));
		var differentCharge = signedObservation(payment.get("providerTransactionReference").asText(), "900099",
				"15000000", "VND", "00", "00", "TEST0001");
		assertThat(eventService.processIpn(differentCharge).responseCode()).isEqualTo("99");
		assertCompleted(fixture, payment, 2);
		assertThat(eventRepository.findAll()).extracting(e -> e.getEffectStatus())
				.containsExactlyInAnyOrder(ProviderEventEffectStatus.APPLIED, ProviderEventEffectStatus.PENDING_S2_03);
	}

	private Map<String,String> success(JsonNode payment) {
		return signedObservation(payment.get("providerTransactionReference").asText(), "900001", "15000000", "VND", "00", "00", "TEST0001");
	}

	@Test
	void workerRecoversIngestionCommitBeforeBusinessProcessingCrash() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		observations.recordIpn(success(payment));
		assertPending(fixture, payment);
		retryJob.retryPending();
		retryJob.retryPending();
		assertCompleted(fixture, payment, 1);
	}

	@Test
	void sameProviderChargeCannotConfirmTwoDifferentPaymentsConcurrently() throws Exception {
		Fixture first = fixture();
		JsonNode firstPayment = createPayment(first);
		Fixture second = fixture();
		JsonNode secondPayment = createPayment(second);
		assertThat(race(success(firstPayment), success(secondPayment))).containsExactlyInAnyOrder("00", "99");
		assertThat(paymentRepository.findAll()).extracting(p -> p.getStatus())
				.containsExactlyInAnyOrder(PaymentStatus.PAID, PaymentStatus.PENDING);
		assertThat(bookingRepository.findAll()).extracting(b -> b.getStatus())
				.containsExactlyInAnyOrder(BookingStatus.CONFIRMED, BookingStatus.PENDING_PAYMENT);
		assertThat(historyRepository.count()).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isEqualTo(1);
	}

	@Test
	void canonicalDayLockPrecedesBookingAndPaymentLocks() throws Exception {
		Fixture fixture = fixture();
		JsonNode payment = createPayment(fixture);
		UUID event = observations.recordIpn(success(payment)).eventId();
		try (var executor = Executors.newFixedThreadPool(2)) {
			CountDownLatch bookingLocked = new CountDownLatch(1);
			CountDownLatch releaseBooking = new CountDownLatch(1);
			var holder = executor.submit(() -> transactionTemplate.execute(s -> {
				bookingRepository.findByIdForUpdate(fixture.booking().getId()).orElseThrow();
				bookingLocked.countDown();
				try { if (!releaseBooking.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("lock test timeout"); }
				catch (InterruptedException e) { throw new IllegalStateException(e); }
				return null;
			}));
			assertThat(bookingLocked.await(5, TimeUnit.SECONDS)).isTrue();
			var processor = executor.submit(() -> effects.apply(event));
			try {
				long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
				while (jdbcTemplate.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND query LIKE '%from bookings%'", Integer.class) == 0
						&& System.nanoTime() < deadline) Thread.sleep(20);
				// A separate connection cannot take the day lock while processor waits for booking.
				assertThatThrownBy(() -> transactionTemplate.execute(s -> jdbcTemplate.queryForList(
						"SELECT * FROM field_occupancy_days WHERE field_id = ? AND booking_date = ? FOR UPDATE NOWAIT",
						fixture.booking().getField().getId(), fixture.booking().getBookingDate())))
						.isInstanceOf(DataAccessException.class);
			} finally { releaseBooking.countDown(); }
			holder.get(15, TimeUnit.SECONDS);
			assertThat(processor.get(15, TimeUnit.SECONDS)).isEqualTo(OnlinePaymentEffectService.Outcome.APPLIED);
		}
		assertCompleted(fixture, payment, 1);
	}

	private Map<String,String> distinctSuccess(JsonNode payment) {
		var event = success(payment);
		event.remove("vnp_SecureHash");
		event.put("vnp_BankCode", "NCB");
		String canonical = new TreeMap<>(event).entrySet().stream().map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8)
				+ "=" + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
		event.put("vnp_SecureHash", hmac(canonical));
		return event;
	}

	private List<String> race(Map<String,String> firstEvent, Map<String,String> secondEvent) throws Exception {
		try (var executor = Executors.newFixedThreadPool(2)) {
			CountDownLatch start = new CountDownLatch(1);
			var first = executor.submit(() -> { start.await(); return eventService.processIpn(firstEvent); });
			var second = executor.submit(() -> { start.await(); return eventService.processIpn(secondEvent); });
			start.countDown();
			return List.of(first.get(30, TimeUnit.SECONDS).responseCode(), second.get(30, TimeUnit.SECONDS).responseCode());
		}
	}

	private void assertCompleted(Fixture fixture, JsonNode payment, int evidenceCount) {
		assertThat(paymentRepository.findById(payment.get("id").asLong()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.PAID);
		assertThat(bookingRepository.findById(fixture.booking().getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CONFIRMED);
		assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(fixture.booking().getId())).singleElement().satisfies(h -> {
			assertThat(h.getActorType()).isEqualTo(BookingTransitionActor.SYSTEM);
			assertThat(h.getSource()).isEqualTo(BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK);
			assertThat(h.getCorrelationId()).startsWith("VNPAY-EVENT-");
		});
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notifications WHERE type = 'BOOKING_CONFIRMED'", Integer.class)).isEqualTo(1);
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_PAID'", Integer.class)).isEqualTo(2);
		assertThat(eventRepository.count()).isEqualTo(evidenceCount);
	}

	private void assertPending(Fixture fixture, JsonNode payment) {
		assertThat(paymentRepository.findById(payment.get("id").asLong()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.PENDING);
		assertThat(bookingRepository.findById(fixture.booking().getId()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING_PAYMENT);
		assertThat(historyRepository.findAllByBookingIdOrderByCreatedAtAscIdAsc(fixture.booking().getId())).isEmpty();
		assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM online_payment_completions", Integer.class)).isZero();
	}

	private String occupancySnapshot() {
		return jdbcTemplate.queryForObject("SELECT row_to_json(o)::text FROM field_slot_occupancies o", String.class);
	}

	private void failOn(String table, String operation, String condition) {
		jdbcTemplate.execute("CREATE FUNCTION s2_03_fail() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF " + condition
				+ " THEN RAISE EXCEPTION 'test transactional failure' USING ERRCODE = '23514'; END IF; RETURN NEW; END; $$");
		jdbcTemplate.execute("CREATE TRIGGER s2_03_fail BEFORE " + operation + " ON " + table + " FOR EACH ROW EXECUTE FUNCTION s2_03_fail()");
	}

	private void dropFailure(String table) {
		jdbcTemplate.execute("DROP TRIGGER s2_03_fail ON " + table);
		jdbcTemplate.execute("DROP FUNCTION s2_03_fail()");
	}

	private UUID cloneEvidence(UUID original, String assignment) {
		UUID id = UUID.randomUUID();
		// Clone with a new observation identity before the immutable UPDATE trigger exists for this new row.
		jdbcTemplate.execute("ALTER TABLE payment_provider_events DISABLE TRIGGER trg_provider_event_observation_immutable");
		try {
			jdbcTemplate.update("""
					INSERT INTO payment_provider_events SELECT (jsonb_populate_record(NULL::payment_provider_events,
					to_jsonb(e) || jsonb_build_object('event_id', ?::text, 'event_fingerprint', ?::text))).*
					FROM payment_provider_events e WHERE event_id = ?
					""", id.toString(), id.toString().replace("-", "").repeat(2), original);
			jdbcTemplate.update("UPDATE payment_provider_events SET " + assignment + " WHERE event_id = ?", id);
		} finally { jdbcTemplate.execute("ALTER TABLE payment_provider_events ENABLE TRIGGER trg_provider_event_observation_immutable"); }
		return id;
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
        return fixture(true);
    }

    private record Slot(User owner, User customer, Stadium stadium, Field field, LocalDate date, FieldSlotPlan plan) {}

    private Slot publishedSlot() {
            String suffix = Long.toUnsignedString(System.nanoTime());
            User owner = createUser("owner-" + suffix + "@example.com", "Owner", UserRole.OWNER);
            User customer = createUser("customer-" + suffix + "@example.com", "Customer", UserRole.CUSTOMER);
            Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(owner, "VNPay Stadium", null,
                    "123 Nguyen Hue", "Ben Nghe", "District 1", "Ho Chi Minh City", "+84901234567", StadiumStatus.ACTIVE));
            Field field = fieldRepository.saveAndFlush(Field.create(stadium, "VNPay Field", FieldType.FIVE_A_SIDE, null, null));
            LocalDate date = LocalDate.now(ZoneOffset.UTC).plusDays(2);
            FieldSlotPlan plan = FieldSlotPlan.createDraft(field, "S2-03 test plan", 60, 0,
                    LocalTime.of(8,0), LocalTime.of(12,0), date.minusDays(1), date.plusDays(30));
            plan.replaceDays(Set.of(date.getDayOfWeek()));
            plan.replaceTemplates(List.of(new FieldSlotPlan.TemplateDefinition(LocalTime.of(8,0), BOOKING_TOTAL, true, 0)));
            plan.publish();
            plans.saveAndFlush(plan);
            return new Slot(owner, customer, stadium, field, date, plan);
    }

    private Fixture createBookingThroughApi() throws Exception {
        Slot slot = transactionTemplate.execute(status -> publishedSlot());
        mockMvc.perform(put("/api/owner/stadiums/{id}/cancellation-policy", slot.stadium().getId())
                .header("Authorization", "Bearer " + tokenService.createAccessToken(slot.owner()))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tiers":[{"cutoffMinutes":1440,"refundPercentage":100},{"cutoffMinutes":0,"refundPercentage":0}]}
                        """))
                .andExpect(status().isOk());
        var result = mockMvc.perform(post("/api/bookings")
                .header("Authorization", "Bearer " + tokenService.createAccessToken(slot.customer()))
                .header("Idempotency-Key", UUID.randomUUID())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"fieldId":%d,"bookingDate":"%s","slotTemplateId":%d,
                         "contactName":"Test customer","contactPhone":"+84901234567"}
                        """.formatted(slot.field().getId(), slot.date(), slot.plan().getTemplates().getFirst().getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cancellationPolicySnapshot.policyVersion").value(1))
                .andReturn();
        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        return new Fixture(slot.customer(), bookingRepository.findById(id).orElseThrow());
    }

    private Fixture fixture(boolean nativePolicy) {
        return transactionTemplate.execute(status -> {
            Slot slot = publishedSlot();
            User customer = slot.customer();
            Field field = slot.field();
            LocalDate date = slot.date();
            FieldSlotPlan plan = slot.plan();
            var template = plan.getTemplates().getFirst();
            var policy = ProvenancedCancellationPolicySnapshot.nativeSnapshot(new CancellationPolicySnapshot(
                    1, 1L, 1L, List.of(CancellationPolicyTierSnapshot.of(0, BigDecimal.ZERO))));
            if (!nativePolicy) policy = ProvenancedCancellationPolicySnapshot.legacyUnknown();
            // Other orchestration cases deliberately isolate a native or legacy policy snapshot.
            Booking booking = Booking.createOnlineFixedSlot("BK-EFFECT-" + (++bookingSequence), customer, field,
                    date, template, LocalTime.of(8,0), LocalTime.of(9,0), 60, BOOKING_TOTAL, policy,
                    UUID.randomUUID(), "a".repeat(64), Instant.now(), customer.getFullName(), "+84901234567", null);
            bookingRepository.saveAndFlush(booking);
            days.insertIfAbsent(field.getId(), date, Instant.now());
            UUID source = UUID.randomUUID();
            FieldSlotOccupancy occupancy = FieldSlotOccupancy.fixedSlot(UUID.randomUUID(), field, date, plan,
                    template, booking.getStartAt(), booking.getEndAt(), OccupancySourceType.ONLINE_BOOKING,
                    source, Instant.now(), OccupancyActorType.SYSTEM, null, UUID.randomUUID());
            occupancies.saveAndFlush(occupancy);
            generations.saveAndFlush(OccupancySourceGeneration.create(occupancy.getId(), source,
                    OccupancySourceType.ONLINE_BOOKING, 1, OccupancySourceAggregate.booking(booking.getId()), Instant.now()));
            booking.attachOccupancy(OccupancyReference.booking(occupancy.getId(), source, OccupancySourceType.ONLINE_BOOKING));
            bookingRepository.saveAndFlush(booking);
            return new Fixture(customer, booking);
        });
    }

    private User createUser(String email, String name, UserRole role) {
		User user = User.createCustomer(email, null, passwordEncoder.encode("StrongPass123"), name);
		user.changeRole(role);
		return userRepository.saveAndFlush(user);
	}

    private void cleanDatabase() {
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS s2_03_fail ON booking_status_history");
        jdbcTemplate.execute("DROP TRIGGER IF EXISTS s2_03_fail ON payment_provider_events");
        jdbcTemplate.execute("DROP FUNCTION IF EXISTS s2_03_fail()");
        jdbcTemplate.execute("TRUNCATE TABLE users CASCADE");
    }

    private record Fixture(User customer, Booking booking) {
	}
}
