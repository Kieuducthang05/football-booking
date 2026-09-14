package com.footballbooking.booking.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.BookingResponse;
import com.footballbooking.booking.api.CreateBookingRequest;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingStatusHistory;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.application.FixedSlotBookingResolver;
import com.footballbooking.pricing.application.FixedSlotBookingSnapshot;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class BookingService {

	private static final int BOOKING_CODE_RANDOM_BYTES = 15;

	private final BookingRepository bookingRepository;
	private final BookingStatusHistoryRepository statusHistoryRepository;
	private final FieldRepository fieldRepository;
	private final UserRepository userRepository;
	private final FixedSlotBookingResolver fixedSlotBookingResolver;
	private final BookingConflictService bookingConflictService;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom secureRandom;
	private final Clock clock;

	public BookingService(
			BookingRepository bookingRepository,
			BookingStatusHistoryRepository statusHistoryRepository,
			FieldRepository fieldRepository,
			UserRepository userRepository,
			FixedSlotBookingResolver fixedSlotBookingResolver,
			BookingConflictService bookingConflictService,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			SecureRandom secureRandom,
			Clock clock) {
		this.bookingRepository = bookingRepository;
		this.statusHistoryRepository = statusHistoryRepository;
		this.fieldRepository = fieldRepository;
		this.userRepository = userRepository;
		this.fixedSlotBookingResolver = fixedSlotBookingResolver;
		this.bookingConflictService = bookingConflictService;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	@Transactional
	public BookingResponse create(CreateBookingRequest request) {
		validateBookingDate(request);
		Long customerId = currentUserProvider.requireUserId();
		User customer = userRepository.findById(customerId)
				.orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

		// Serialize booking creation for this field so the final overlap query sees
		// any earlier concurrent request after that request commits.
		Field field = fieldRepository.findByIdForUpdate(request.fieldId())
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
		if (field.getStatus() != FieldStatus.ACTIVE
				|| field.getStadium().getStatus() != StadiumStatus.ACTIVE) {
			throw new BusinessException(
					"FIELD_NOT_AVAILABLE",
					"The requested field is not available for booking",
					HttpStatus.CONFLICT);
		}

		FixedSlotBookingSnapshot slot = fixedSlotBookingResolver.resolve(
				field.getId(),
				request.bookingDate(),
				request.slotTemplateId());
		if (!bookingConflictService.findOccupyingIntervals(
				field.getId(),
				request.bookingDate(),
				slot.startTime(),
				slot.endTime()).isEmpty()) {
			throw new BusinessException(
					"SLOT_ALREADY_BOOKED",
					"The requested booking time is no longer available",
					HttpStatus.CONFLICT);
		}

		Instant creationInstant = clock.instant();
		Booking booking = Booking.createFixedSlot(
				generateBookingCode(),
				customer,
				field,
				request.bookingDate(),
				slot.slotTemplate(),
				slot.startTime(),
				slot.endTime(),
				slot.durationMinutes(),
				slot.priceAmount(),
				creationInstant,
				normalizeRequired(request.contactName()),
				request.contactPhone(),
				normalizeOptional(request.notes()));
		Booking saved;
		try {
			saved = bookingRepository.saveAndFlush(booking);
		}
		catch (DataIntegrityViolationException exception) {
			if (isFixedSlotUniqueViolation(exception)) {
				throw new BusinessException(
						"SLOT_ALREADY_BOOKED",
						"The requested slot was just booked by another customer",
						HttpStatus.CONFLICT);
			}
			throw exception;
		}
		eventPublisher.publishEvent(new BookingCreatedEvent(
				saved.getId(),
				saved.getBookingCode(),
				saved.getCustomer().getId(),
				saved.getField().getStadium().getOwner().getId()));
		return BookingResponse.from(saved);
	}

	@Transactional(readOnly = true)
	public List<BookingResponse> listMine() {
		return bookingRepository.findAllByCustomerIdOrderByCreatedAtDesc(
				currentUserProvider.requireUserId())
				.stream()
				.map(BookingResponse::from)
				.toList();
	}

	@Transactional(readOnly = true)
	public BookingResponse getMine(Long bookingId) {
		return BookingResponse.from(bookingRepository.findByIdAndCustomerId(
				bookingId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found")));
	}

	@Transactional
	public BookingResponse cancel(Long bookingId) {
		Booking booking = bookingRepository.findOwnedByIdForUpdate(
				bookingId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		if (booking.getStatus() == BookingStatus.CANCELLED) {
			return BookingResponse.from(booking);
		}
		if (!booking.isCancellable()) {
			throw new BusinessException(
					"BOOKING_CANNOT_BE_CANCELLED",
					"A booking in status %s cannot be cancelled".formatted(booking.getStatus()),
					HttpStatus.CONFLICT);
		}
		BookingStatus oldStatus = booking.getStatus();
		Instant transitionAt = clock.instant();
		booking.cancel(transitionAt);
		Booking saved = bookingRepository.saveAndFlush(booking);
		statusHistoryRepository.saveAndFlush(BookingStatusHistory.record(
				saved,
				oldStatus,
				BookingStatus.CANCELLED,
				saved.getCustomer(),
				null,
				transitionAt));
		eventPublisher.publishEvent(new BookingStatusChangedEvent(
				saved.getId(),
				saved.getCustomer().getId(),
				saved.getField().getStadium().getOwner().getId(),
				oldStatus,
				BookingStatus.CANCELLED,
				saved.getCustomer().getId(),
				null));
		eventPublisher.publishEvent(new PaidBookingRefundRequestedEvent(
				saved.getId(),
				saved.getCustomer().getId(),
				"Cancelled by customer"));
		return BookingResponse.from(saved);
	}

	private void validateBookingDate(CreateBookingRequest request) {
		if (request.bookingDate().isBefore(
				LocalDate.now(clock.withZone(BookingTemporalSnapshot.BUSINESS_ZONE)))) {
			throw new BusinessException(
					"INVALID_BOOKING_DATE",
					"Booking date must be today or in the future",
					HttpStatus.BAD_REQUEST);
		}
	}

	private boolean isFixedSlotUniqueViolation(DataIntegrityViolationException exception) {
		Throwable cause = exception.getMostSpecificCause();
		return cause != null
				&& cause.getMessage() != null
				&& cause.getMessage().contains("ux_bookings_active_fixed_slot");
	}

	private String generateBookingCode() {
		byte[] bytes = new byte[BOOKING_CODE_RANDOM_BYTES];
		secureRandom.nextBytes(bytes);
		return "BK-" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private String normalizeRequired(String value) {
		return value.trim().replaceAll("\\s+", " ");
	}

	private String normalizeOptional(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
