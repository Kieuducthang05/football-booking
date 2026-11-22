package com.footballbooking.payment.application;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.application.PaidBookingRefundRequestedEvent;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.payment.api.CreatePaymentRequest;
import com.footballbooking.payment.api.PaymentResponse;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentAttempt;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.Refund;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;

@Service
public class PaymentService {

	private static final int PAYMENT_REFERENCE_BYTES = 24;
	private static final List<PaymentStatus> ACTIVE_STATUSES = List.of(
			PaymentStatus.UNPAID,
			PaymentStatus.PENDING,
			PaymentStatus.PAID,
			PaymentStatus.NEEDS_REVIEW);
	private static final List<BookingStatus> PAYABLE_BOOKING_STATUSES = List.of(
			BookingStatus.PENDING_PAYMENT,
			BookingStatus.PENDING_CONFIRMATION,
			BookingStatus.CONFIRMED);

	private final PaymentRepository paymentRepository;
	private final RefundRepository refundRepository;
	private final BookingRepository bookingRepository;
	private final CurrentUserProvider currentUserProvider;
	private final PaymentAttemptService attemptService;
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom secureRandom;
	private final Clock clock;

	public PaymentService(
			PaymentRepository paymentRepository,
			RefundRepository refundRepository,
			BookingRepository bookingRepository,
			CurrentUserProvider currentUserProvider,
			PaymentAttemptService attemptService,
			ApplicationEventPublisher eventPublisher,
			SecureRandom secureRandom,
			Clock clock) {
		this.paymentRepository = paymentRepository;
		this.refundRepository = refundRepository;
		this.bookingRepository = bookingRepository;
		this.currentUserProvider = currentUserProvider;
		this.attemptService = attemptService;
		this.eventPublisher = eventPublisher;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	@Transactional
	public PaymentResponse create(CreatePaymentRequest request, String requestIpAddress) {
		Long customerId = currentUserProvider.requireUserId();
		if (request.method() == PaymentMethod.CASH) {
			throw new BusinessException(
					"CASH_PAYMENT_OWNER_ONLY",
					"Cash payments can only be created by the Owner offline booking flow",
					HttpStatus.FORBIDDEN);
		}
		if (request.method() != PaymentMethod.VNPAY) {
			throw new BusinessException(
					"PAYMENT_METHOD_NOT_AVAILABLE",
					"Only the configured VNPay merchant flow is available for online checkout",
					HttpStatus.CONFLICT);
		}
		Booking booking = bookingRepository.findOwnedByIdForUpdate(request.bookingId(), customerId)
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		ensureBookingIsPayable(booking);

		List<Payment> activePayments = paymentRepository
				.findAllByBookingIdAndStatusInForUpdate(booking.getId(), ACTIVE_STATUSES);
		if (!activePayments.isEmpty()) {
			Payment activePayment = activePayments.getFirst();
			String code = activePayment.getStatus() == PaymentStatus.PAID
					? "BOOKING_ALREADY_PAID"
					: "PAYMENT_ALREADY_IN_PROGRESS";
			throw conflict(code, "Booking already has an active payment");
		}

		Payment payment = Payment.create(
				booking,
				requireAuthoritativeGrossAmount(booking),
				request.method(),
				generateReference("PAY-", PAYMENT_REFERENCE_BYTES));
		Payment saved = paymentRepository.saveAndFlush(payment);
		PaymentAttempt attempt = attemptService.createInitialAttempt(saved, requestIpAddress);
		return toResponse(saved, attempt);
	}

	@Transactional(readOnly = true)
	public PaymentResponse getMine(Long paymentId) {
		Payment payment = paymentRepository.findByIdAndBookingCustomerId(
				paymentId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
		return toResponse(payment, attemptService.latestAttempt(payment).orElse(null));
	}

	@Transactional(readOnly = true)
	public List<PaymentResponse> listMine(Long bookingId) {
		bookingRepository.findByIdAndCustomerId(bookingId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		return paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(bookingId)
				.stream()
				.map(payment -> toResponse(payment, attemptService.latestAttempt(payment).orElse(null)))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<PaymentResponse> listForOwner(Long bookingId) {
		bookingRepository.findOwnedById(bookingId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		return paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(bookingId)
				.stream()
				.map(payment -> toResponse(payment, attemptService.latestAttempt(payment).orElse(null)))
				.toList();
	}

	@Transactional
	public PaymentResponse markCashPaid(Long paymentId) {
		Payment observed = paymentRepository.findById(paymentId)
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
		Booking booking = bookingRepository.findOwnerOwnedByIdForUpdate(
				observed.getBooking().getId(),
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
		Payment payment = paymentRepository.findByIdForUpdate(paymentId)
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

		if (payment.getMethod() != PaymentMethod.CASH) {
			throw conflict("PAYMENT_METHOD_NOT_CASH", "Only cash payments can be recorded manually");
		}
		if (payment.getStatus() == PaymentStatus.PAID) {
			return toResponse(payment, attemptService.latestAttempt(payment).orElse(null));
		}
		if (payment.getStatus() != PaymentStatus.UNPAID) {
			throw paymentFinalized(payment);
		}
		if (isCancelledBooking(booking)) {
			throw conflict("BOOKING_NOT_PAYABLE", "A cancelled booking cannot be paid");
		}

		PaymentStatus oldStatus = payment.getStatus();
		payment.markPaid(null, Instant.now(clock));
		Payment saved = paymentRepository.saveAndFlush(payment);
		publishStatusChanged(saved, oldStatus);
		return toResponse(saved, attemptService.latestAttempt(saved).orElse(null));
	}

	@EventListener
	@Transactional
	public void refundPaidPayment(PaidBookingRefundRequestedEvent event) {
		List<Payment> payments = paymentRepository.findAllByBookingIdAndStatusInForUpdate(
				event.bookingId(),
				ACTIVE_STATUSES);
		if (payments.isEmpty()) {
			return;
		}

		String reason = normalizeReason(
				event.reason(),
				"Booking was cancelled or rejected");
		for (Payment payment : payments) {
			if (payment.getStatus() == PaymentStatus.PAID) {
				createCompatibilityRefundIntent(payment, reason);
			}
		}
	}

	private void ensureBookingIsPayable(Booking booking) {
		if (!PAYABLE_BOOKING_STATUSES.contains(booking.getStatus())) {
			throw conflict(
					"BOOKING_NOT_PAYABLE",
					"A booking in status %s cannot be paid".formatted(booking.getStatus()));
		}
	}

	private BigDecimal requireAuthoritativeGrossAmount(Booking booking) {
		if (!booking.hasAuthoritativeFinancialSnapshot()) {
			throw conflict(
					"BOOKING_FINANCIAL_SNAPSHOT_REQUIRES_REVIEW",
					"Booking does not have an authoritative financial snapshot");
		}
		// Keep the current payment/check-out representation compatible while the
		// authoritative snapshot itself remains integer VND.
		return booking.getFinancialSnapshot().getGrossAmount().setScale(2);
	}

	private boolean isCancelledBooking(Booking booking) {
		return booking.getStatus() == BookingStatus.CANCELLED
				|| booking.getStatus() == BookingStatus.REJECTED
				|| booking.getStatus() == BookingStatus.EXPIRED;
	}

	private String normalizeReason(String reason, String fallback) {
		if (reason == null || reason.isBlank()) {
			return fallback;
		}
		return reason.trim().replaceAll("\\s+", " ");
	}

	private String generateReference(String prefix, int randomBytes) {
		byte[] bytes = new byte[randomBytes];
		secureRandom.nextBytes(bytes);
		return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private PaymentResponse toResponse(Payment payment, PaymentAttempt attempt) {
		return PaymentResponse.from(
				payment,
				attempt == null ? null : attemptService.checkoutUrl(attempt),
				attempt,
				refundRepository.findAllByPaymentIdOrderByCreatedAtDescIdDesc(payment.getId()));
	}

	private void createCompatibilityRefundIntent(Payment payment, String reason) {
		String attemptReference = "RF-COMPAT-" + payment.getPaymentReference();
		if (refundRepository.findByAttemptReference(attemptReference).isPresent()) {
			return;
		}
		refundRepository.saveAndFlush(Refund.createPending(
				payment,
				payment.getAmount(),
				attemptReference,
				reason,
				Instant.now(clock)));
	}

	private void publishStatusChanged(Payment payment, PaymentStatus oldStatus) {
		Booking booking = payment.getBooking();
		eventPublisher.publishEvent(new PaymentStatusChangedEvent(
				payment.getId(),
				booking.getId(),
				booking.getCustomer().getId(),
				booking.getField().getStadium().getOwner().getId(),
				oldStatus,
				payment.getStatus()));
	}

	private BusinessException paymentFinalized(Payment payment) {
		return conflict(
				"PAYMENT_ALREADY_FINALIZED",
				"Payment is already in status %s".formatted(payment.getStatus()));
	}

	private BusinessException conflict(String code, String message) {
		return new BusinessException(code, message, HttpStatus.CONFLICT);
	}
}
