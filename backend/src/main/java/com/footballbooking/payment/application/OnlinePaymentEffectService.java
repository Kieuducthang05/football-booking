package com.footballbooking.payment.application;

import java.time.Clock;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.application.BookingTransitionService;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.occupancy.domain.FieldOccupancyDayId;
import com.footballbooking.occupancy.domain.FieldSlotOccupancy;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.occupancy.infrastructure.FieldOccupancyDayRepository;
import com.footballbooking.occupancy.infrastructure.FieldSlotOccupancyRepository;
import com.footballbooking.occupancy.infrastructure.OccupancySourceGenerationRepository;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentProviderEvent;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.ProviderEventEffectStatus;
import com.footballbooking.payment.domain.ProviderEventResult;
import com.footballbooking.payment.domain.ProviderEventVerificationStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.PaymentProviderEventRepository;

/** Consumes only persisted provider evidence; never parses or verifies raw payloads. */
@Service
public class OnlinePaymentEffectService {

	public enum Outcome { APPLIED, ALREADY_APPLIED, NOT_APPLICABLE, FAILED }

	private final JdbcTemplate jdbc;
	private final BookingRepository bookings;
	private final PaymentRepository payments;
	private final PaymentProviderEventRepository events;
	private final FieldOccupancyDayRepository days;
	private final FieldSlotOccupancyRepository occupancies;
	private final OccupancySourceGenerationRepository generations;
	private final BookingTransitionService transitions;
	private final ApplicationEventPublisher publisher;
	private final Clock clock;

	public OnlinePaymentEffectService(JdbcTemplate jdbc, BookingRepository bookings,
			PaymentRepository payments, PaymentProviderEventRepository events,
			FieldOccupancyDayRepository days, FieldSlotOccupancyRepository occupancies,
			OccupancySourceGenerationRepository generations, BookingTransitionService transitions,
			ApplicationEventPublisher publisher, Clock clock) {
		this.jdbc = jdbc; this.bookings = bookings; this.payments = payments; this.events = events;
		this.days = days; this.occupancies = occupancies; this.generations = generations;
		this.transitions = transitions; this.publisher = publisher; this.clock = clock;
	}

	@Transactional
	public Outcome apply(UUID eventId) {
		// Scalar discovery avoids stale JPA entities being cached before their locks.
		var scopes = jdbc.query("""
				SELECT p.id payment_id, b.id booking_id, b.field_id, b.booking_date
				FROM payment_provider_events e JOIN payments p ON p.id = e.payment_id
				JOIN bookings b ON b.id = p.booking_id
				WHERE e.event_id = ? AND e.verification_status = 'VERIFIED'
				AND e.signature_verified AND e.normalized_result = 'SUCCESS'
				AND e.effect_status <> 'NOT_APPLICABLE'
				""", (rs, n) -> new Scope(rs.getLong("payment_id"), rs.getLong("booking_id"),
					rs.getLong("field_id"), rs.getObject("booking_date", LocalDate.class)), eventId);
		if (scopes.isEmpty()) return Outcome.NOT_APPLICABLE;
		Scope scope = scopes.getFirst();
		// Combined canonical order: day -> booking -> payment -> occupancy -> event.
		days.findByIdForUpdate(new FieldOccupancyDayId(scope.fieldId(), scope.date()))
				.orElseThrow(() -> failure("ONLINE_OCCUPANCY_DAY_MISSING"));
		Booking booking = bookings.findByIdForUpdate(scope.bookingId()).orElseThrow();
		Payment payment = payments.findByIdForUpdate(scope.paymentId()).orElseThrow();
		require(booking.getField().getId().equals(scope.fieldId())
				&& booking.getBookingDate().equals(scope.date()), "ONLINE_SCOPE_CHANGED");
		var reference = booking.getOccupancyReference();
		require(reference != null, "ONLINE_OCCUPANCY_MISSING");
		FieldSlotOccupancy occupancy = occupancies.findByIdForUpdate(reference.getOccupancyId())
				.orElseThrow(() -> failure("ONLINE_OCCUPANCY_MISSING"));
		PaymentProviderEvent event = events.findByIdForUpdate(eventId).orElseThrow();
		validateEvidence(event, payment, booking);

		var completions = jdbc.query("""
				SELECT applied_event_id, provider_transaction_id, merchant_account_fingerprint,
				       booking_id FROM online_payment_completions WHERE payment_id = ?
				""", (rs, n) -> new Completion(rs.getObject(1, UUID.class), rs.getString(2),
					rs.getString(3), rs.getLong(4)), payment.getId());
		if (!completions.isEmpty()) {
			Completion completion = completions.getFirst();
			require(payment.getStatus() == PaymentStatus.PAID
					&& booking.getStatus() == BookingStatus.CONFIRMED
					&& completion.bookingId().equals(booking.getId())
					&& completion.transactionId().equals(event.getProviderTransactionId())
					&& completion.transactionId().equals(payment.getProviderTransactionId())
					&& completion.merchant().equals(event.getMerchantAccountFingerprint()),
					"ONLINE_COMPLETION_INCONSISTENT");
			validateOccupancy(booking, occupancy);
			if (event.getEffectStatus() == ProviderEventEffectStatus.PENDING_S2_03) {
				finalizeEvent(eventId, completion.eventId(), "ALREADY_APPLIED");
			}
			return Outcome.ALREADY_APPLIED;
		}
		require(event.getEffectStatus() == ProviderEventEffectStatus.PENDING_S2_03,
				"ONLINE_EFFECT_INCONSISTENT");
		require(booking.getStatus() == BookingStatus.PENDING_PAYMENT, "ONLINE_BOOKING_INELIGIBLE");
		require(payment.getStatus() == PaymentStatus.PENDING, "ONLINE_PAYMENT_INELIGIBLE");
		require(booking.getCancellationPolicySnapshot() != null, "ONLINE_BOOKING_POLICY_SNAPSHOT_MISSING");
		validateOccupancy(booking, occupancy);
		require(!payments.existsByProviderAndProviderTransactionIdAndIdNot(
				PaymentProvider.VNPAY, event.getProviderTransactionId(), payment.getId()),
				"ONLINE_PROVIDER_TRANSACTION_CONFLICT");
		payment.markPaid(event.getProviderTransactionId(), clock.instant());
		payments.saveAndFlush(payment);
		transitions.confirmAfterVerifiedPayment(booking, payment, "VNPAY-EVENT-" + eventId);
		publisher.publishEvent(new PaymentStatusChangedEvent(payment.getId(), booking.getId(),
				booking.getCustomer().getId(), booking.getField().getStadium().getOwner().getId(),
				PaymentStatus.PENDING, PaymentStatus.PAID));
		jdbc.update("""
				INSERT INTO online_payment_completions (payment_id, booking_id, applied_event_id,
				provider, merchant_account_fingerprint, provider_transaction_id, completed_at)
				VALUES (?, ?, ?, 'VNPAY', ?, ?, ?)
				""", payment.getId(), booking.getId(), eventId, event.getMerchantAccountFingerprint(),
				event.getProviderTransactionId(), Timestamp.from(clock.instant()));
		finalizeEvent(eventId, eventId, "APPLIED");
		return Outcome.APPLIED;
	}

	private void validateEvidence(PaymentProviderEvent event, Payment payment, Booking booking) {
		PaymentAttempt attempt = event.getAttempt();
		require(event.isSignatureVerified()
				&& event.getVerificationStatus() == ProviderEventVerificationStatus.VERIFIED
				&& event.getNormalizedResult() == ProviderEventResult.SUCCESS
				&& event.getRejectionReason() == null && attempt != null, "ONLINE_EVENT_UNTRUSTED");
		require(event.getProvider() == PaymentProvider.VNPAY
				&& attempt.getProvider() == PaymentProvider.VNPAY
				&& payment.getMethod() == PaymentMethod.VNPAY && payment.getProvider() == PaymentProvider.VNPAY
				&& event.getPayment().getId().equals(payment.getId())
				&& attempt.getPayment().getId().equals(payment.getId())
				&& payment.getBooking().getId().equals(booking.getId())
				&& attempt.getAttemptId() != null
				&& Objects.equals(event.getMerchantTransactionReference(), attempt.getMerchantTransactionReference())
				&& hasText(event.getMerchantTransactionReference())
				&& Objects.equals(event.getMerchantAccountFingerprint(), attempt.getMerchantAccountFingerprint())
				&& hasText(event.getMerchantAccountFingerprint())
				&& hasText(payment.getPaymentReference()) && hasText(event.getProviderTransactionId())
				&& !event.getProviderTransactionId().equals("0"), "ONLINE_IDENTITY_MISMATCH");
		require(booking.hasAuthoritativeFinancialSnapshot()
				&& event.getAmount() != null && event.getAmount().signum() > 0
				&& event.getAmount().stripTrailingZeros().scale() <= 0
				&& event.getAmount().compareTo(attempt.getExpectedAmount()) == 0
				&& event.getAmount().compareTo(payment.getAmount()) == 0
				&& event.getAmount().compareTo(booking.getFinancialSnapshot().getGrossAmount()) == 0
				&& "VND".equals(event.getCurrency()) && "VND".equals(attempt.getCurrency())
				&& "VND".equals(booking.getFinancialSnapshot().getCurrency()), "ONLINE_AMOUNT_CURRENCY_MISMATCH");
	}

	private void validateOccupancy(Booking booking, FieldSlotOccupancy occupancy) {
		var ref = booking.getOccupancyReference();
		var generation = generations.findById(occupancy.getId())
				.orElseThrow(() -> failure("ONLINE_OCCUPANCY_GENERATION_MISSING"));
		require(occupancy.isActive() && ref.getSourceType() == OccupancySourceType.ONLINE_BOOKING
				&& occupancy.getSourceType() == ref.getSourceType()
				&& occupancy.getSourceId().equals(ref.getSourceId())
				&& occupancy.getField().getId().equals(booking.getField().getId())
				&& occupancy.getBookingDate().equals(booking.getBookingDate())
				&& Objects.equals(occupancy.getStartAt(), booking.getStartAt())
				&& Objects.equals(occupancy.getEndAt(), booking.getEndAt())
				&& booking.getSlotTemplate() != null && occupancy.getSlotTemplate() != null
				&& occupancy.getSlotTemplate().getId().equals(booking.getSlotTemplate().getId())
				&& generation.belongsTo(OccupancySourceAggregate.booking(booking.getId()))
				&& generation.getSourceId().equals(ref.getSourceId())
				&& generation.getSourceType() == ref.getSourceType(), "ONLINE_OCCUPANCY_INCONSISTENT");
	}

	private void finalizeEvent(UUID eventId, UUID appliedEventId, String status) {
		int count = jdbc.update("""
				UPDATE payment_provider_events SET effect_status = ?, applied_event_id = ?,
				effect_completed_at = ?, last_effect_attempt_at = ?, effect_failure_code = NULL
				WHERE event_id = ? AND effect_status = 'PENDING_S2_03'
				""", status, appliedEventId, Timestamp.from(clock.instant()),
				Timestamp.from(clock.instant()), eventId);
		require(count == 1, "ONLINE_EFFECT_FINALIZATION_CONFLICT");
	}

	private static boolean hasText(String text) { return text != null && !text.isBlank(); }
	private static void require(boolean condition, String code) { if (!condition) throw failure(code); }
	private static BusinessException failure(String code) { return new BusinessException(code, "Online payment effect requires review or retry"); }
	private record Scope(Long paymentId, Long bookingId, Long fieldId, LocalDate date) {}
	private record Completion(UUID eventId, String transactionId, String merchant, Long bookingId) {}
}
