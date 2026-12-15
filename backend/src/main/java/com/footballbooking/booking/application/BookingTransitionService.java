package com.footballbooking.booking.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingStatusHistory;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.domain.PaymentStatus;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.user.domain.User;

/**
 * The sole production boundary allowed to mutate a persisted booking status.
 * Intent-specific entry points establish trusted actor/source metadata before
 * the shared policy validates and records the transition atomically.
 */
@Service
public class BookingTransitionService {

	private final BookingRepository bookingRepository;
	private final BookingStatusHistoryRepository historyRepository;
	private final PaymentRepository paymentRepository;
	private final BookingTransitionPolicy policy;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;
	private final BookingCompletionBoundary completionBoundary;

	public BookingTransitionService(
			BookingRepository bookingRepository,
			BookingStatusHistoryRepository historyRepository,
			PaymentRepository paymentRepository,
			BookingTransitionPolicy policy,
			ApplicationEventPublisher eventPublisher,
			Clock clock,
			BookingCompletionBoundary completionBoundary) {
		this.bookingRepository = bookingRepository;
		this.historyRepository = historyRepository;
		this.paymentRepository = paymentRepository;
		this.policy = policy;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
		this.completionBoundary = completionBoundary;
	}

	@Transactional
	public Booking cancelPendingPaymentByCustomer(
			Long bookingId,
			Long customerId,
			String correlationId) {
		Booking booking = bookingRepository.findOwnedByIdForUpdate(bookingId, customerId)
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		if (booking.getStatus() == BookingStatus.CANCELLED) {
			return booking;
		}
		if (booking.getStatus() == BookingStatus.CONFIRMED) {
			throw new BusinessException(
					"CANCELLATION_POLICY_REQUIRED",
					"Confirmed booking cancellation requires S2-05A policy/refund orchestration",
					HttpStatus.CONFLICT);
		}
		requireDownstreamReleaseOrchestrationAbsent(booking, "S2-05A");
		return execute(
				booking,
				new BookingTransitionCommand(
						BookingStatus.CANCELLED,
						BookingTransitionActor.CUSTOMER,
						BookingTransitionSource.CUSTOMER_CANCEL,
						booking.getCustomer(),
						"CUSTOMER_CANCELLED_PENDING_PAYMENT",
						correlationId),
				paymentFacts(booking.getId()));
	}

	@Transactional
	public Booking completeOfflineByOwner(
			Long bookingId,
			Long ownerId,
			String correlationId) {
		Booking booking = completionBoundary.lock(bookingId, ownerId);
		return complete(booking,
				new BookingTransitionCommand(
						BookingStatus.COMPLETED,
						BookingTransitionActor.OWNER,
						BookingTransitionSource.OWNER_OFFLINE_COMPLETION,
						booking.getField().getStadium().getOwner(),
						"OWNER_COMPLETED_OFFLINE_BOOKING",
						correlationId),
				paymentFacts(booking.getId())).booking();
	}

	@Transactional
	public Booking confirmAfterVerifiedPayment(
			Booking lockedBooking,
			Payment lockedPayment,
			String correlationId) {
		boolean sameBooking = lockedPayment.getBooking() == lockedBooking
				|| (lockedPayment.getBooking().getId() != null
						&& lockedPayment.getBooking().getId().equals(lockedBooking.getId()));
		boolean expectedAmount = lockedBooking.getFinancialSnapshot() != null
				&& lockedBooking.getFinancialSnapshot().getGrossAmount() != null
				&& lockedPayment.getAmount().compareTo(
						lockedBooking.getFinancialSnapshot().getGrossAmount()) == 0;
		boolean verified = lockedPayment.getStatus() == PaymentStatus.PAID
				&& lockedPayment.getMethod().isOnline()
				&& lockedPayment.getMethod() != PaymentMethod.MOCK
				&& lockedPayment.getProvider() == lockedPayment.getMethod().provider()
				&& hasText(lockedPayment.getPaymentReference())
				&& hasText(lockedPayment.getProviderTransactionId())
				&& sameBooking
				&& expectedAmount;
		return execute(
				lockedBooking,
				new BookingTransitionCommand(
						BookingStatus.CONFIRMED,
						BookingTransitionActor.SYSTEM,
						BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK,
						null,
						"VERIFIED_ONLINE_PAYMENT_CONFIRMED",
						correlationId),
				new BookingTransitionFacts(verified, verified, false));
	}

	@Transactional
	public Booking expirePendingPayment(Long bookingId, String correlationId) {
		Booking booking = bookingRepository.findByIdForUpdate(bookingId)
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		requireDownstreamReleaseOrchestrationAbsent(booking, "S2-04");
		return execute(
				booking,
				new BookingTransitionCommand(
						BookingStatus.EXPIRED,
						BookingTransitionActor.SYSTEM,
						BookingTransitionSource.PAYMENT_EXPIRATION,
						null,
						"PAYMENT_WINDOW_EXPIRED",
						correlationId),
				paymentFacts(bookingId));
	}

	@Transactional
	public Booking completeBySystem(Long bookingId, String correlationId) {
		return completeDueBySystem(bookingId, correlationId).booking();
	}

	@Transactional
	public CompletionResult completeDueBySystem(Long bookingId, String correlationId) {
		Booking booking = completionBoundary.lock(bookingId, null);
		return complete(booking,
				new BookingTransitionCommand(
						BookingStatus.COMPLETED,
						BookingTransitionActor.SYSTEM,
						BookingTransitionSource.SYSTEM_COMPLETION,
						null,
						"BOOKING_END_REACHED",
						correlationId),
				new BookingTransitionFacts(false, false, false));
	}

	public record CompletionResult(Booking booking, boolean changed) {}

	private CompletionResult complete(Booking booking, BookingTransitionCommand command,
			BookingTransitionFacts facts) {
		// Replays still validate ownership/source and the released historical claim.
		if (command.actorType() == BookingTransitionActor.OWNER && !facts.hasOfflineCashPayment()) {
			throw new BusinessException("BOOKING_STATUS_TRANSITION_NOT_ALLOWED",
					"Owner completion requires an offline cash booking", HttpStatus.CONFLICT);
		}
		if (booking.getStatus() != BookingStatus.CONFIRMED && booking.getStatus() != BookingStatus.COMPLETED) {
			policy.validate(booking, command, facts, clock.instant());
		}
		var occupancy = completionBoundary.validateAndLockOccupancy(booking,
				command.actorType() == BookingTransitionActor.OWNER);
		if (booking.getStatus() == BookingStatus.COMPLETED) {
			return new CompletionResult(booking, false);
		}
		Booking saved = execute(booking, command, facts);
		completionBoundary.release(occupancy, saved, command);
		return new CompletionResult(saved, true);
	}

	Booking execute(
			Booking booking,
			BookingTransitionCommand command,
			BookingTransitionFacts facts) {
		return executeAt(booking, command, facts, clock.instant());
	}

	// Use the same post-lock instant for the policy tier, guard, audit and release.
	Booking executeAt(Booking booking, BookingTransitionCommand command,
			BookingTransitionFacts facts, Instant transitionAt) {
		policy.validate(booking, command, facts, transitionAt);

		BookingStatus oldStatus = booking.getStatus();
		booking.applyGuardedTransition(command.targetStatus(), transitionAt);
		Booking saved = bookingRepository.saveAndFlush(booking);
		historyRepository.saveAndFlush(BookingStatusHistory.record(
				saved,
				oldStatus,
				command.targetStatus(),
				command.actor(),
				command.actorType(),
				command.source(),
				command.reason(),
				command.correlationId(),
				transitionAt));
		publishStatusChanged(saved, oldStatus, command);
		return saved;
	}

	private BookingTransitionFacts paymentFacts(Long bookingId) {
		List<Payment> payments = paymentRepository
				.findAllByBookingIdOrderByCreatedAtDescIdDesc(bookingId);
		boolean paid = payments.stream().anyMatch(payment -> payment.getStatus() == PaymentStatus.PAID);
		boolean offlineCash = payments.stream().anyMatch(
				payment -> payment.getMethod() == PaymentMethod.CASH);
		return new BookingTransitionFacts(false, paid, offlineCash);
	}

	private boolean hasText(String value) {
		return value != null && !value.isBlank();
	}

	private void requireDownstreamReleaseOrchestrationAbsent(
			Booking booking,
			String owningTask) {
		if (booking.getOccupancyReference() != null) {
			throw new BusinessException(
					"BOOKING_LIFECYCLE_ORCHESTRATION_REQUIRED",
					"Canonical occupancy release must be orchestrated atomically by " + owningTask,
					HttpStatus.CONFLICT);
		}
	}

	private void publishStatusChanged(
			Booking booking,
			BookingStatus oldStatus,
			BookingTransitionCommand command) {
		User actor = command.actor();
		eventPublisher.publishEvent(new BookingStatusChangedEvent(
				booking.getId(),
				booking.getCustomer().getId(),
				booking.getField().getStadium().getOwner().getId(),
				oldStatus,
				command.targetStatus(),
				actor == null ? null : actor.getId(),
				command.reason()));
	}
}
