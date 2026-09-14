package com.footballbooking.booking.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.BookingResponse;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingStatusHistory;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.user.domain.User;

@Service
public class OwnerBookingManagementService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final BookingRepository bookingRepository;
	private final BookingStatusHistoryRepository statusHistoryRepository;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public OwnerBookingManagementService(
			BookingRepository bookingRepository,
			BookingStatusHistoryRepository statusHistoryRepository,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			Clock clock) {
		this.bookingRepository = bookingRepository;
		this.statusHistoryRepository = statusHistoryRepository;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<BookingResponse> list(
			Long stadiumId,
			Long fieldId,
			LocalDate date,
			BookingStatus status,
			int page,
			int size) {
		validateListParameters(stadiumId, fieldId, page, size);
		PageRequest pageRequest = PageRequest.of(
				page,
				size,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")));
		Page<Booking> bookings = bookingRepository.searchOwnedBookings(
				currentUserProvider.requireUserId(),
				stadiumId,
				fieldId,
				date,
				status,
				pageRequest);
		return PageResponse.of(
				bookings.getContent().stream().map(BookingResponse::from).toList(),
				page,
				size,
				bookings.getTotalElements());
	}

	@Transactional(readOnly = true)
	public BookingResponse get(Long bookingId) {
		return BookingResponse.from(bookingRepository.findOwnedById(
				bookingId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found")));
	}

	@Transactional
	public BookingResponse confirm(Long bookingId) {
		return transition(
				bookingId,
				BookingStatus.PENDING_CONFIRMATION,
				BookingStatus.CONFIRMED,
				null).response();
	}

	@Transactional
	public BookingResponse reject(Long bookingId, String rejectionReason) {
		String reason = rejectionReason.trim().replaceAll("\\s+", " ");
		TransitionResult result = transition(
				bookingId,
				BookingStatus.PENDING_CONFIRMATION,
				BookingStatus.REJECTED,
				reason);
		eventPublisher.publishEvent(new PaidBookingRefundRequestedEvent(
				result.response().id(),
				result.customerId(),
				reason));
		return result.response();
	}

	@Transactional
	public BookingResponse complete(Long bookingId) {
		return transition(
				bookingId,
				BookingStatus.CONFIRMED,
				BookingStatus.COMPLETED,
				null).response();
	}

	private TransitionResult transition(
			Long bookingId,
			BookingStatus requiredStatus,
			BookingStatus targetStatus,
			String reason) {
		Long ownerId = currentUserProvider.requireUserId();
		Booking booking = bookingRepository.findOwnerOwnedByIdForUpdate(bookingId, ownerId)
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		if (booking.getStatus() != requiredStatus) {
			throw transitionNotAllowed(booking.getStatus(), targetStatus);
		}

		BookingStatus oldStatus = booking.getStatus();
		User actor = booking.getField().getStadium().getOwner();
		Instant transitionAt = clock.instant();
		booking.changeStatus(targetStatus, transitionAt);
		Booking saved = bookingRepository.saveAndFlush(booking);
		statusHistoryRepository.saveAndFlush(BookingStatusHistory.record(
				saved,
				oldStatus,
				targetStatus,
				actor,
				reason,
				transitionAt));
		eventPublisher.publishEvent(new BookingStatusChangedEvent(
				saved.getId(),
				saved.getCustomer().getId(),
				ownerId,
				oldStatus,
				targetStatus,
				actor.getId(),
				reason));
		return new TransitionResult(BookingResponse.from(saved), saved.getCustomer().getId());
	}

	private void validateListParameters(Long stadiumId, Long fieldId, int page, int size) {
		if (stadiumId != null && stadiumId < 1) {
			throw validationError("stadiumId must be greater than zero");
		}
		if (fieldId != null && fieldId < 1) {
			throw validationError("fieldId must be greater than zero");
		}
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > MAXIMUM_PAGE_SIZE) {
			throw validationError("size must be between 1 and 100");
		}
	}

	private BusinessException transitionNotAllowed(
			BookingStatus currentStatus,
			BookingStatus targetStatus) {
		return new BusinessException(
				"BOOKING_STATUS_TRANSITION_NOT_ALLOWED",
				"Booking cannot transition from %s to %s".formatted(currentStatus, targetStatus),
				HttpStatus.CONFLICT);
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	private record TransitionResult(BookingResponse response, Long customerId) {
	}
}
