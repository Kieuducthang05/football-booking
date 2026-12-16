package com.footballbooking.booking.application;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.BookingResponse;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.payment.application.CashCollectionService;

@Service
public class OwnerBookingManagementService {

	private static final int MAXIMUM_PAGE_SIZE = 100;

	private final BookingRepository bookingRepository;
	private final CashCollectionService collections;
	private final CurrentUserProvider currentUserProvider;
	private final BookingTransitionService transitionService;

	public OwnerBookingManagementService(
			BookingRepository bookingRepository,
			CurrentUserProvider currentUserProvider,
			BookingTransitionService transitionService,
			CashCollectionService collections) {
		this.collections = collections;
		this.bookingRepository = bookingRepository;
		this.currentUserProvider = currentUserProvider;
		this.transitionService = transitionService;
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
		Booking booking = bookingRepository.findOwnedById(
				bookingId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		return BookingResponse.from(booking, collections.actions(booking));
	}

	@Transactional
	public BookingResponse confirm(Long bookingId) {
		requireOwnedForUpdate(bookingId);
		throw legacyTransitionUnavailable();
	}

	@Transactional
	public BookingResponse reject(Long bookingId, String rejectionReason) {
		requireOwnedForUpdate(bookingId);
		throw legacyTransitionUnavailable();
	}

	@Transactional
	public BookingResponse complete(Long bookingId) {
		return BookingResponse.from(transitionService.completeOfflineByOwner(
				bookingId,
				currentUserProvider.requireUserId(),
				UUID.randomUUID().toString()));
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

	private BusinessException legacyTransitionUnavailable() {
		return new BusinessException(
				"BOOKING_LEGACY_TRANSITION_UNAVAILABLE",
				"Legacy PENDING_CONFIRMATION/REJECTED transitions are read-only until an explicit migration decision",
				HttpStatus.CONFLICT);
	}

	private void requireOwnedForUpdate(Long bookingId) {
		bookingRepository.findOwnerOwnedByIdForUpdate(
				bookingId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

}
