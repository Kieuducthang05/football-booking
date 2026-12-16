package com.footballbooking.booking.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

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
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.occupancy.application.OccupancyClaim;
import com.footballbooking.occupancy.application.OccupancyKey;
import com.footballbooking.occupancy.application.ReserveOccupancyCommand;
import com.footballbooking.occupancy.application.ReserveOccupancyWork;
import com.footballbooking.occupancy.application.UnifiedOccupancyCommandService;
import com.footballbooking.occupancy.domain.OccupancyActorType;
import com.footballbooking.occupancy.domain.OccupancyReference;
import com.footballbooking.occupancy.domain.OccupancySourceAggregate;
import com.footballbooking.occupancy.domain.OccupancySourceType;
import com.footballbooking.occupancy.infrastructure.OccupancyConstraintViolationTranslator;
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
	private final BookingTransitionService transitionService;
	private final FieldRepository fieldRepository;
	private final UserRepository userRepository;
	private final FixedSlotBookingResolver fixedSlotBookingResolver;
	private final UnifiedOccupancyCommandService occupancyCommandService;
	private final OnlineBookingCancellationPolicyGate cancellationPolicyGate;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom secureRandom;
	private final Clock clock;
	private final BookingDetailView details;

	public BookingService(
			BookingRepository bookingRepository,
			BookingStatusHistoryRepository statusHistoryRepository,
			BookingTransitionService transitionService,
			FieldRepository fieldRepository,
			UserRepository userRepository,
			FixedSlotBookingResolver fixedSlotBookingResolver,
			UnifiedOccupancyCommandService occupancyCommandService,
			OnlineBookingCancellationPolicyGate cancellationPolicyGate,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			SecureRandom secureRandom,
			Clock clock,
			BookingDetailView details) {
		this.details = details;
		this.bookingRepository = bookingRepository;
		this.statusHistoryRepository = statusHistoryRepository;
		this.transitionService = transitionService;
		this.fieldRepository = fieldRepository;
		this.userRepository = userRepository;
		this.fixedSlotBookingResolver = fixedSlotBookingResolver;
		this.occupancyCommandService = occupancyCommandService;
		this.cancellationPolicyGate = cancellationPolicyGate;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.secureRandom = secureRandom;
		this.clock = clock;
	}

	public OnlineBookingCreateResult create(
			UUID commandKey,
			CreateBookingRequest request) {
		OnlineBookingCreateIntent intent = OnlineBookingCreateIntent.from(request);
		String fingerprint = intent.fingerprint();
		Long customerId = currentUserProvider.requireUserId();
		Optional<Booking> committed = bookingRepository
				.findByCustomerIdAndCreateCommandKey(customerId, commandKey);
		if (committed.isPresent()) {
			return replay(committed.get(), fingerprint);
		}
		validateBookingDate(intent.bookingDate());

		ReserveOccupancyCommand command = new ReserveOccupancyCommand(
				UUID.randomUUID(),
				UUID.randomUUID(),
				OccupancySourceType.ONLINE_BOOKING,
				OccupancyActorType.USER,
				customerId,
				commandKey);
		try {
			BookingResponse created = occupancyCommandService.reserve(
					command,
					new OnlineBookingReserveWork(
							customerId, commandKey, fingerprint, intent))
					.domainResult();
			return OnlineBookingCreateResult.created(created);
		}
		catch (RuntimeException exception) {
			Optional<Booking> winner = bookingRepository
					.findByCustomerIdAndCreateCommandKey(customerId, commandKey);
			if (winner.isPresent()) {
				return replay(winner.get(), fingerprint);
			}
			// The day guard references the field before lockAndReread can report its absence.
			if (exception instanceof DataIntegrityViolationException violation
					&& OccupancyConstraintViolationTranslator.isMissingDayField(violation.getMostSpecificCause())) {
				throw new ResourceNotFoundException("Field not found");
			}
			throw exception;
		}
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
		return details.forCustomer(bookingRepository.findByIdAndCustomerId(
				bookingId,
				currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found")));
	}

	public BookingResponse cancel(Long bookingId) {
		return BookingResponse.from(transitionService.cancelPendingPaymentByCustomer(
				bookingId,
				currentUserProvider.requireUserId(),
				UUID.randomUUID().toString()));
	}

	private void validateBookingDate(LocalDate bookingDate) {
		if (bookingDate.isBefore(
				LocalDate.now(clock.withZone(BookingTemporalSnapshot.BUSINESS_ZONE)))) {
			throw new BusinessException(
					"INVALID_BOOKING_DATE",
					"Booking date must be today or in the future",
					HttpStatus.BAD_REQUEST);
		}
	}

	private String generateBookingCode() {
		byte[] bytes = new byte[BOOKING_CODE_RANDOM_BYTES];
		secureRandom.nextBytes(bytes);
		return "BK-" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private OnlineBookingCreateResult replay(Booking booking, String fingerprint) {
		if (!fingerprint.equals(booking.getCreateCommandFingerprint())) {
			throw new BusinessException(
					"IDEMPOTENCY_KEY_REUSE_CONFLICT",
					"The idempotency key was already used for a different booking intent",
					HttpStatus.CONFLICT);
		}
		return OnlineBookingCreateResult.replayed(BookingResponse.from(booking));
	}

	private final class OnlineBookingReserveWork
			implements ReserveOccupancyWork<BookingResponse> {

		private final Long customerId;
		private final UUID commandKey;
		private final String fingerprint;
		private final OnlineBookingCreateIntent intent;
		private Booking booking;
		private OccupancyClaim claim;
		private BookingResponse result;

		private OnlineBookingReserveWork(
				Long customerId,
				UUID commandKey,
				String fingerprint,
				OnlineBookingCreateIntent intent) {
			this.customerId = customerId;
			this.commandKey = commandKey;
			this.fingerprint = fingerprint;
			this.intent = intent;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(new OccupancyKey(intent.fieldId(), intent.bookingDate()));
		}

		@Override
		public void lockAndReread() {
			Optional<Booking> existing = bookingRepository
					.findByCustomerIdAndCreateCommandKeyForUpdate(customerId, commandKey);
			if (existing.isPresent()) {
				if (!fingerprint.equals(existing.get().getCreateCommandFingerprint())) {
					throw new BusinessException(
							"IDEMPOTENCY_KEY_REUSE_CONFLICT",
							"The idempotency key was already used for a different booking intent",
							HttpStatus.CONFLICT);
				}
				throw new CommittedOnlineBookingReplay();
			}

			User customer = userRepository.findById(customerId)
					.orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
			Field field = fieldRepository.findByIdForUpdate(intent.fieldId())
					.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
			if (field.getStatus() != FieldStatus.ACTIVE
					|| field.getStadium().getStatus() != StadiumStatus.ACTIVE) {
				throw new BusinessException(
						"FIELD_NOT_AVAILABLE",
						"The requested field is not available for booking",
						HttpStatus.CONFLICT);
			}

			FixedSlotBookingSnapshot slot = fixedSlotBookingResolver.resolve(
					field.getId(), intent.bookingDate(), intent.slotTemplateId());
			var policySnapshot = cancellationPolicyGate.requireValidSnapshot(field.getStadium());
			// Return the same deadline on POST and GET (PostgreSQL TIMESTAMPTZ precision).
			Instant creationInstant = clock.instant().plusNanos(500).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
			booking = Booking.createOnlineFixedSlot(
					generateBookingCode(),
					customer,
					field,
					intent.bookingDate(),
					slot.slotTemplate(),
					slot.startTime(),
					slot.endTime(),
					slot.durationMinutes(),
					slot.priceAmount(),
					policySnapshot,
					commandKey,
					fingerprint,
					creationInstant,
					intent.contactName(),
					intent.contactPhone(),
					intent.notes());
			booking = bookingRepository.saveAndFlush(booking);
			claim = new OccupancyClaim(
					field.getId(),
					intent.bookingDate(),
					slot.slotTemplate().getPlan().getId(),
					slot.slotTemplate().getId(),
					booking.getStartAt(),
					booking.getEndAt());
		}

		@Override
		public OccupancySourceAggregate sourceAggregate() {
			return OccupancySourceAggregate.booking(booking.getId());
		}

		@Override
		public Optional<UUID> currentOccupancyId() {
			return Optional.empty();
		}

		@Override
		public OccupancyClaim authoritativeClaim() {
			return claim;
		}

		@Override
		public void apply(OccupancyReference occupancyReference) {
			booking.attachOccupancy(occupancyReference);
			Booking saved = bookingRepository.saveAndFlush(booking);
			statusHistoryRepository.saveAndFlush(BookingStatusHistory.initialState(
					saved,
					BookingStatus.PENDING_PAYMENT,
					saved.getCustomer(),
					BookingTransitionActor.CUSTOMER,
					BookingTransitionSource.ONLINE_BOOKING_CREATE,
					"ONLINE_BOOKING_CREATED",
					commandKey.toString(),
					saved.getCreatedAt()));
			eventPublisher.publishEvent(new BookingCreatedEvent(
					saved.getId(),
					saved.getBookingCode(),
					saved.getCustomer().getId(),
					saved.getField().getStadium().getOwner().getId()));
			result = BookingResponse.from(saved);
		}

		@Override
		public BookingResponse result() {
			return result;
		}
	}

	private static final class CommittedOnlineBookingReplay extends RuntimeException {
		private static final long serialVersionUID = 1L;
	}
}
