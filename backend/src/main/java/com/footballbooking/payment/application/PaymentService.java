package com.footballbooking.payment.application;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.application.BookingStatusChangedEvent;
import com.footballbooking.booking.application.PaidBookingRefundRequestedEvent;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingStatusHistory;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.payment.api.CreatePaymentRequest;
import com.footballbooking.payment.api.PaymentCallbackRequest;
import com.footballbooking.payment.api.PaymentCallbackStatus;
import com.footballbooking.payment.api.PaymentResponse;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentProvider;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.domain.Refund;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.payment.infrastructure.RefundRepository;
import com.footballbooking.user.domain.User;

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
	private final BookingStatusHistoryRepository statusHistoryRepository;
	private final CurrentUserProvider currentUserProvider;
	private final PaymentSignatureService signatureService;
	private final PaymentCheckoutUrlFactory checkoutUrlFactory;
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom secureRandom;
	private final Clock clock;

	public PaymentService(
			PaymentRepository paymentRepository,
			RefundRepository refundRepository,
			BookingRepository bookingRepository,
			BookingStatusHistoryRepository statusHistoryRepository,
			CurrentUserProvider currentUserProvider,
			PaymentSignatureService signatureService,
			PaymentCheckoutUrlFactory checkoutUrlFactory,
			ApplicationEventPublisher eventPublisher,
			SecureRandom secureRandom,
			Clock clock) {
		this.paymentRepository = paymentRepository;
		this.refundRepository = refundRepository;
		this.bookingRepository = bookingRepository;
		this.statusHistoryRepository = statusHistoryRepository;
		this.currentUserProvider = currentUserProvider;
		this.signatureService = signatureService;
		this.checkoutUrlFactory = checkoutUrlFactory;
		this.eventPublisher = eventPublisher;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	@Transactional
	public PaymentResponse create(CreatePaymentRequest request) {
		Long customerId = currentUserProvider.requireUserId();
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

		if (request.method().isOnline()
				&& booking.getStatus() == BookingStatus.PENDING_CONFIRMATION) {
			transitionBooking(
					booking,
					BookingStatus.PENDING_PAYMENT,
					booking.getCustomer(),
					"Online payment initiated");
		}
		else if (request.method() == PaymentMethod.CASH
				&& booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
			transitionBooking(
					booking,
					BookingStatus.PENDING_CONFIRMATION,
					booking.getCustomer(),
					"Cash payment selected");
		}

		Payment payment = Payment.create(
				booking,
				requireAuthoritativeGrossAmount(booking),
				request.method(),
				generateReference("PAY-", PAYMENT_REFERENCE_BYTES));
		return toResponse(paymentRepository.saveAndFlush(payment));
	}

	@Transactional(readOnly = true)
	public PaymentResponse getMine(Long paymentId) {
		Payment payment = paymentRepository.findByIdAndBookingCustomerId(
				paymentId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
		return toResponse(payment);
	}

	@Transactional(readOnly = true)
	public List<PaymentResponse> listMine(Long bookingId) {
		bookingRepository.findByIdAndCustomerId(bookingId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		return paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(bookingId)
				.stream()
				.map(this::toResponse)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<PaymentResponse> listForOwner(Long bookingId) {
		bookingRepository.findOwnedById(bookingId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		return paymentRepository.findAllByBookingIdOrderByCreatedAtDescIdDesc(bookingId)
				.stream()
				.map(this::toResponse)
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
			return toResponse(payment);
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
		return toResponse(saved);
	}

	@Transactional
	public PaymentResponse handleCallback(
			String providerValue,
			PaymentCallbackRequest request,
			String suppliedSignature) {
		PaymentProvider provider = parseProvider(providerValue);
		if (!signatureService.verify(provider, request, suppliedSignature)) {
			throw new BusinessException(
					"INVALID_PAYMENT_SIGNATURE",
					"Payment callback signature is invalid",
					HttpStatus.UNAUTHORIZED);
		}

		Payment observed = paymentRepository.findByPaymentReference(request.paymentReference())
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));
		Booking booking = bookingRepository.findByIdForUpdate(observed.getBooking().getId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		Payment payment = paymentRepository.findByIdForUpdate(observed.getId())
				.orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

		validateCallback(provider, request, payment);
		PaymentStatus oldStatus = payment.getStatus();
		if (request.status() == PaymentCallbackStatus.PAID) {
			applyPaidCallback(payment, booking, request.providerTransactionId());
		}
		else {
			applyFailedCallback(payment, request);
		}
		Payment saved = paymentRepository.saveAndFlush(payment);
		if (saved.getStatus() != oldStatus) {
			publishStatusChanged(saved, oldStatus);
		}
		return toResponse(saved);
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

	private void validateCallback(
			PaymentProvider provider,
			PaymentCallbackRequest request,
			Payment payment) {
		if (payment.getProvider() != provider) {
			throw conflict(
					"PAYMENT_PROVIDER_MISMATCH",
					"Callback provider does not match the payment provider");
		}
		if (payment.getAmount().compareTo(request.amount()) != 0) {
			throw conflict(
					"PAYMENT_AMOUNT_MISMATCH",
					"Callback amount does not match the booking amount");
		}
		if (paymentRepository.existsByProviderAndProviderTransactionIdAndIdNot(
				provider,
				request.providerTransactionId(),
				payment.getId())) {
			throw conflict(
					"PROVIDER_TRANSACTION_ALREADY_USED",
					"Provider transaction id is already attached to another payment");
		}
	}

	private void applyPaidCallback(
			Payment payment,
			Booking booking,
			String transactionId) {
		if (payment.getStatus() == PaymentStatus.PAID) {
			requireSameTransaction(payment, transactionId);
			if (isCancelledBooking(booking)) {
				createCompatibilityRefundIntent(
						payment,
						"Payment completed after booking cancellation");
			}
			return;
		}
		if (payment.getStatus() != PaymentStatus.PENDING) {
			throw paymentFinalized(payment);
		}

		Instant now = Instant.now(clock);
		payment.markPaid(transactionId, now);
		if (isCancelledBooking(booking)) {
			createCompatibilityRefundIntent(
					payment,
					"Payment completed after booking cancellation");
		}
		else if (booking.getStatus() == BookingStatus.PENDING_PAYMENT) {
			transitionBooking(
					booking,
					BookingStatus.PENDING_CONFIRMATION,
					booking.getCustomer(),
					"Online payment completed");
		}
	}

	private void applyFailedCallback(Payment payment, PaymentCallbackRequest request) {
		if (payment.getStatus() == PaymentStatus.FAILED) {
			requireSameTransaction(payment, request.providerTransactionId());
			return;
		}
		if (payment.getStatus() == PaymentStatus.PAID) {
			requireSameTransaction(payment, request.providerTransactionId());
			return;
		}
		if (payment.getStatus() != PaymentStatus.PENDING) {
			throw paymentFinalized(payment);
		}
		payment.markFailed(
				request.providerTransactionId(),
				normalizeReason(request.failureReason(), "Provider reported payment failure"));
	}

	private void requireSameTransaction(Payment payment, String transactionId) {
		if (payment.getProviderTransactionId() == null
				|| !payment.getProviderTransactionId().equals(transactionId)) {
			throw conflict(
					"PAYMENT_CALLBACK_CONFLICT",
					"Payment was already finalized by another provider transaction");
		}
	}

	private void transitionBooking(
			Booking booking,
			BookingStatus targetStatus,
			User changedBy,
			String reason) {
		BookingStatus oldStatus = booking.getStatus();
		if (oldStatus == targetStatus) {
			return;
		}
		Instant transitionAt = clock.instant();
		booking.changeStatus(targetStatus, transitionAt);
		Booking saved = bookingRepository.saveAndFlush(booking);
		statusHistoryRepository.saveAndFlush(BookingStatusHistory.record(
				saved,
				oldStatus,
				targetStatus,
				changedBy,
				reason,
				transitionAt));
		eventPublisher.publishEvent(new BookingStatusChangedEvent(
				saved.getId(),
				saved.getCustomer().getId(),
				saved.getField().getStadium().getOwner().getId(),
				oldStatus,
				targetStatus,
				changedBy.getId(),
				reason));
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

	private PaymentProvider parseProvider(String value) {
		try {
			return PaymentProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException | NullPointerException exception) {
			throw new BusinessException(
					"UNSUPPORTED_PAYMENT_PROVIDER",
					"Payment provider is not supported",
					HttpStatus.BAD_REQUEST);
		}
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

	private PaymentResponse toResponse(Payment payment) {
		return PaymentResponse.from(
				payment,
				checkoutUrlFactory.create(payment),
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
