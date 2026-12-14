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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.footballbooking.booking.api.BookingResponse;
import com.footballbooking.booking.api.CreateOwnerOfflineBookingRequest;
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
import com.footballbooking.payment.domain.Payment;
import com.footballbooking.payment.domain.PaymentMethod;
import com.footballbooking.payment.infrastructure.PaymentRepository;
import com.footballbooking.pricing.application.FixedSlotBookingResolver;
import com.footballbooking.pricing.application.FixedSlotBookingSnapshot;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.infrastructure.UserRepository;

@Service
public class OwnerOfflineBookingService {

	private static final int BOOKING_CODE_RANDOM_BYTES = 15;
	private static final int PAYMENT_REFERENCE_RANDOM_BYTES = 24;

	private final BookingRepository bookingRepository;
	private final BookingStatusHistoryRepository statusHistoryRepository;
	private final PaymentRepository paymentRepository;
	private final FieldRepository fieldRepository;
	private final UserRepository userRepository;
	private final FixedSlotBookingResolver fixedSlotBookingResolver;
	private final UnifiedOccupancyCommandService occupancyCommandService;
	private final CurrentUserProvider currentUserProvider;
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom secureRandom;
	private final Clock clock;
	private final OnlineBookingCancellationPolicyGate cancellationPolicyGate;

	public OwnerOfflineBookingService(
			BookingRepository bookingRepository,
			BookingStatusHistoryRepository statusHistoryRepository,
			PaymentRepository paymentRepository,
			FieldRepository fieldRepository,
			UserRepository userRepository,
			FixedSlotBookingResolver fixedSlotBookingResolver,
			UnifiedOccupancyCommandService occupancyCommandService,
			CurrentUserProvider currentUserProvider,
			ApplicationEventPublisher eventPublisher,
			SecureRandom secureRandom,
			Clock clock,
			OnlineBookingCancellationPolicyGate cancellationPolicyGate) {
		this.bookingRepository = bookingRepository;
		this.statusHistoryRepository = statusHistoryRepository;
		this.paymentRepository = paymentRepository;
		this.fieldRepository = fieldRepository;
		this.userRepository = userRepository;
		this.fixedSlotBookingResolver = fixedSlotBookingResolver;
		this.occupancyCommandService = occupancyCommandService;
		this.currentUserProvider = currentUserProvider;
		this.eventPublisher = eventPublisher;
		this.secureRandom = secureRandom;
		this.clock = clock;
		this.cancellationPolicyGate = cancellationPolicyGate;
	}

	public BookingResponse create(CreateOwnerOfflineBookingRequest request) {
		Long ownerId = currentUserProvider.requireUserId();
		validateBookingDate(request.bookingDate());
		ReserveOccupancyCommand command = new ReserveOccupancyCommand(
				UUID.randomUUID(),
				UUID.randomUUID(),
				OccupancySourceType.OFFLINE_BOOKING,
				OccupancyActorType.USER,
				ownerId,
				UUID.randomUUID());
		return occupancyCommandService.reserve(
				command,
				new OfflineBookingReserveWork(ownerId, request, command.correlationId()))
				.domainResult();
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

	private String randomReference(String prefix, int byteCount) {
		byte[] bytes = new byte[byteCount];
		secureRandom.nextBytes(bytes);
		return prefix + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private final class OfflineBookingReserveWork
			implements ReserveOccupancyWork<BookingResponse> {

		private final Long ownerId;
		private final CreateOwnerOfflineBookingRequest request;
		private final UUID correlationId;
		private User owner;
		private Booking booking;
		private OccupancyClaim claim;
		private BookingResponse result;

		private OfflineBookingReserveWork(
				Long ownerId,
				CreateOwnerOfflineBookingRequest request,
				UUID correlationId) {
			this.ownerId = ownerId;
			this.request = request;
			this.correlationId = correlationId;
		}

		@Override
		public Collection<OccupancyKey> lockKeys() {
			return List.of(new OccupancyKey(request.fieldId(), request.bookingDate()));
		}

		@Override
		public void lockAndReread() {
			owner = userRepository.findById(ownerId)
					.orElseThrow(() -> new ResourceNotFoundException("Owner not found"));
			Field field = fieldRepository.findOwnedByIdForUpdate(request.fieldId(), ownerId)
					.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
			if (field.getStatus() != FieldStatus.ACTIVE
					|| field.getStadium().getStatus() != StadiumStatus.ACTIVE) {
				throw new BusinessException(
						"FIELD_NOT_AVAILABLE",
						"The requested field is not available for booking",
						HttpStatus.CONFLICT);
			}
			User customer = userRepository.findByIdForUpdate(request.customerId())
					.filter(User::isActive)
					.filter(candidate -> candidate.getRole() == UserRole.CUSTOMER)
					.orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
			FixedSlotBookingSnapshot slot = fixedSlotBookingResolver.resolve(
					field.getId(), request.bookingDate(), request.slotTemplateId());
			Instant creationInstant = clock.instant();
			booking = Booking.createOfflineFixedSlotWithPolicy(
					randomReference("BK-", BOOKING_CODE_RANDOM_BYTES),
					customer,
					field,
					request.bookingDate(),
					slot.slotTemplate(),
					slot.startTime(),
					slot.endTime(),
					slot.durationMinutes(),
					slot.priceAmount(),
					cancellationPolicyGate.requireValidSnapshot(field.getStadium()),
					creationInstant,
					request.contactName(),
					request.contactPhone(),
					request.notes());
			booking = bookingRepository.saveAndFlush(booking);
			paymentRepository.saveAndFlush(Payment.create(
					booking,
					booking.getFinancialSnapshot().getGrossAmount(),
					PaymentMethod.CASH,
					randomReference("PAY-", PAYMENT_REFERENCE_RANDOM_BYTES)));
			claim = new OccupancyClaim(
					field.getId(),
					request.bookingDate(),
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
					BookingStatus.CONFIRMED,
					owner,
					BookingTransitionActor.OWNER,
					BookingTransitionSource.OWNER_OFFLINE_BOOKING_CREATE,
					"OWNER_OFFLINE_BOOKING_CREATED_PAYMENT_UNPAID_CASH_OCCUPANCY_RESERVED",
					correlationId.toString(),
					saved.getCreatedAt()));
			eventPublisher.publishEvent(new BookingCreatedEvent(
					saved.getId(),
					saved.getBookingCode(),
					saved.getCustomer().getId(),
					ownerId));
			result = BookingResponse.from(saved);
		}

		@Override
		public BookingResponse result() {
			return result;
		}
	}
}
