package com.footballbooking.booking.application;

import java.time.Instant;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.common.exception.BusinessException;

@Component
public class BookingTransitionPolicy {

	private static final Map<BookingStatus, Set<BookingStatus>> ALLOWED_PAIRS = Map.of(
			BookingStatus.PENDING_PAYMENT, Set.of(
					BookingStatus.CONFIRMED,
					BookingStatus.CANCELLED,
					BookingStatus.EXPIRED),
			BookingStatus.CONFIRMED, Set.of(
					BookingStatus.CANCELLED,
					BookingStatus.COMPLETED));

	public boolean isAllowedPair(BookingStatus from, BookingStatus to) {
		return ALLOWED_PAIRS.getOrDefault(from, Set.of()).contains(to);
	}

	void validate(
			Booking booking,
			BookingTransitionCommand command,
			BookingTransitionFacts facts,
			Instant now) {
		BookingStatus from = booking.getStatus();
		BookingStatus to = command.targetStatus();
		if (!isAllowedPair(from, to)) {
			throw denied(from, to, "The booking transition is not in the accepted matrix");
		}

		validateActorIdentity(booking, command);
		if (from == BookingStatus.PENDING_PAYMENT && to == BookingStatus.CONFIRMED) {
			if (command.source() == BookingTransitionSource.MOCK_PAYMENT_SUCCESS) {
				requireActorSource(command, BookingTransitionActor.SYSTEM,
						BookingTransitionSource.MOCK_PAYMENT_SUCCESS, from, to);
				if (!facts.appliedMockPayment() || !facts.hasPaidPayment() || facts.verifiedOnlinePayment()) {
					throw denied(from, to, "Persisted MOCK success required");
				}
				if (booking.getExpiresAt() == null || !now.isBefore(booking.getExpiresAt())) {
					throw new BusinessException("MOCK_PAYMENT_NOT_OPEN", "Payment window closed", HttpStatus.CONFLICT);
				}
			} else {
				validateOnlineConfirmation(from, to, command, facts);
			}
		}
		else if (from == BookingStatus.PENDING_PAYMENT && to == BookingStatus.CANCELLED) {
			requireActorSource(command,
					BookingTransitionActor.CUSTOMER,
					BookingTransitionSource.CUSTOMER_CANCEL,
					from,
					to);
		}
		else if (from == BookingStatus.PENDING_PAYMENT && to == BookingStatus.EXPIRED) {
			validateExpiry(booking, command, facts, now);
		}
		else if (from == BookingStatus.CONFIRMED && to == BookingStatus.CANCELLED) {
			validateConfirmedCancellation(booking, command, now);
		}
		else if (from == BookingStatus.CONFIRMED && to == BookingStatus.COMPLETED) {
			validateCompletion(booking, command, facts, now);
		}
	}

	private void validateOnlineConfirmation(
			BookingStatus from,
			BookingStatus to,
			BookingTransitionCommand command,
			BookingTransitionFacts facts) {
		requireActorSource(command,
				BookingTransitionActor.SYSTEM,
				BookingTransitionSource.VERIFIED_PAYMENT_CALLBACK,
				from,
				to);
		if (!facts.verifiedOnlinePayment()) {
			throw denied(from, to, "A verified paid online payment is required");
		}
	}

	private void validateExpiry(
			Booking booking,
			BookingTransitionCommand command,
			BookingTransitionFacts facts,
			Instant now) {
		requireActorSource(command,
				BookingTransitionActor.SYSTEM,
				BookingTransitionSource.PAYMENT_EXPIRATION,
				booking.getStatus(),
				command.targetStatus());
		if (booking.getExpiresAt() == null) {
			throw timeRequiresReview("Booking has no authoritative expiresAt");
		}
		if (now.isBefore(booking.getExpiresAt())) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Booking has not reached expiresAt");
		}
		if (facts.hasPaidPayment()) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"A paid booking cannot expire");
		}
	}

	private void validateConfirmedCancellation(
			Booking booking,
			BookingTransitionCommand command,
			Instant now) {
		boolean customer = command.actorType() == BookingTransitionActor.CUSTOMER
				&& command.source() == BookingTransitionSource.CUSTOMER_CANCEL;
		boolean owner = command.actorType() == BookingTransitionActor.OWNER
				&& command.source() == BookingTransitionSource.OWNER_CANCEL;
		if (!customer && !owner) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Confirmed cancellation requires the customer or owning Owner source");
		}
		if (booking.getStartAt() == null) {
			throw timeRequiresReview("Booking has no authoritative startAt");
		}
		if (!now.isBefore(booking.getStartAt())) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Normal cancellation is not allowed at or after startAt");
		}
	}

	private void validateCompletion(
			Booking booking,
			BookingTransitionCommand command,
			BookingTransitionFacts facts,
			Instant now) {
		boolean system = command.actorType() == BookingTransitionActor.SYSTEM
				&& command.source() == BookingTransitionSource.SYSTEM_COMPLETION;
		boolean offlineOwner = command.actorType() == BookingTransitionActor.OWNER
				&& command.source() == BookingTransitionSource.OWNER_OFFLINE_COMPLETION
				&& facts.hasOfflineCashPayment();
		if (!system && !offlineOwner) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Completion requires the system or the owning Owner of an offline cash booking");
		}
		if (booking.getEndAt() == null) {
			throw timeRequiresReview("Booking has no authoritative endAt");
		}
		if (now.isBefore(booking.getEndAt())) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Booking cannot complete before endAt");
		}
	}

	private void validateActorIdentity(Booking booking, BookingTransitionCommand command) {
		if (command.actorType() == BookingTransitionActor.CUSTOMER
				&& !sameUser(command.actor(), booking.getCustomer())) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Customer actor does not own the booking");
		}
		if (command.actorType() == BookingTransitionActor.OWNER
				&& !sameUser(command.actor(), booking.getField().getStadium().getOwner())) {
			throw denied(booking.getStatus(), command.targetStatus(),
					"Owner actor does not own the booking field");
		}
	}

	private boolean sameUser(
			com.footballbooking.user.domain.User first,
			com.footballbooking.user.domain.User second) {
		return first == second
				|| (first.getId() != null && first.getId().equals(second.getId()));
	}

	private void requireActorSource(
			BookingTransitionCommand command,
			BookingTransitionActor actor,
			BookingTransitionSource source,
			BookingStatus from,
			BookingStatus to) {
		if (command.actorType() != actor || command.source() != source) {
			throw denied(from, to, "Actor/source is not authorized for this transition");
		}
	}

	private BusinessException denied(BookingStatus from, BookingStatus to, String detail) {
		return new BusinessException(
				"BOOKING_STATUS_TRANSITION_NOT_ALLOWED",
				"Booking cannot transition from %s to %s: %s".formatted(from, to, detail),
				HttpStatus.CONFLICT);
	}

	private BusinessException timeRequiresReview(String detail) {
		return new BusinessException(
				"BOOKING_TIME_REQUIRES_REVIEW",
				detail,
				HttpStatus.CONFLICT);
	}
}
