package com.footballbooking.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.booking.api.CreateBookingRequest;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.occupancy.application.UnifiedOccupancyCommandService;
import com.footballbooking.pricing.application.FixedSlotBookingResolver;
import com.footballbooking.user.infrastructure.UserRepository;

class BookingServiceTests {

	@Test
	void rejectsPastBookingBeforeReadingUserOrFieldData() {
		BookingRepository bookingRepository = mock(BookingRepository.class);
		BookingStatusHistoryRepository historyRepository = mock(BookingStatusHistoryRepository.class);
		BookingTransitionService transitionService = mock(BookingTransitionService.class);
		FieldRepository fieldRepository = mock(FieldRepository.class);
		UserRepository userRepository = mock(UserRepository.class);
		FixedSlotBookingResolver slotResolver = mock(FixedSlotBookingResolver.class);
		UnifiedOccupancyCommandService occupancyCommandService =
				mock(UnifiedOccupancyCommandService.class);
		OnlineBookingCancellationPolicyGate policyGate =
				mock(OnlineBookingCancellationPolicyGate.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		// 17:30Z is already 00:30 on 2026-07-21 in the locked business timezone.
		Clock clock = Clock.fixed(Instant.parse("2026-07-20T17:30:00Z"), ZoneOffset.UTC);
		BookingService service = new BookingService(
				bookingRepository,
				historyRepository,
				transitionService,
				fieldRepository,
				userRepository,
				slotResolver,
				occupancyCommandService,
				policyGate,
				currentUserProvider,
				eventPublisher,
				new SecureRandom(),
				clock, mock(BookingDetailView.class));
		CreateBookingRequest request = new CreateBookingRequest(
				1L,
				LocalDate.of(2026, 7, 20),
				10L,
				"Customer",
				"+84901234567",
				null);
		UUID commandKey = UUID.randomUUID();
		when(currentUserProvider.requireUserId()).thenReturn(99L);
		when(bookingRepository.findByCustomerIdAndCreateCommandKey(99L, commandKey))
				.thenReturn(Optional.empty());

		BusinessException exception = catchThrowableOfType(
				() -> service.create(commandKey, request),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("INVALID_BOOKING_DATE");
		verifyNoInteractions(
				historyRepository,
				transitionService,
				transitionService,
				fieldRepository,
				userRepository,
				slotResolver,
				occupancyCommandService,
				policyGate,
				eventPublisher);
	}
}
