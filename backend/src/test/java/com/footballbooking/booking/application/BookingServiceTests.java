package com.footballbooking.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import com.footballbooking.booking.api.CreateBookingRequest;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.application.FixedSlotBookingResolver;
import com.footballbooking.user.infrastructure.UserRepository;

class BookingServiceTests {

	@Test
	void rejectsPastBookingBeforeReadingUserOrFieldData() {
		BookingRepository bookingRepository = mock(BookingRepository.class);
		BookingStatusHistoryRepository historyRepository = mock(BookingStatusHistoryRepository.class);
		FieldRepository fieldRepository = mock(FieldRepository.class);
		UserRepository userRepository = mock(UserRepository.class);
		FixedSlotBookingResolver slotResolver = mock(FixedSlotBookingResolver.class);
		BookingConflictService conflictService = mock(BookingConflictService.class);
		CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);
		ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
		// 17:30Z is already 00:30 on 2026-07-21 in the locked business timezone.
		Clock clock = Clock.fixed(Instant.parse("2026-07-20T17:30:00Z"), ZoneOffset.UTC);
		BookingService service = new BookingService(
				bookingRepository,
				historyRepository,
				fieldRepository,
				userRepository,
				slotResolver,
				conflictService,
				currentUserProvider,
				eventPublisher,
				new SecureRandom(),
				clock);
		CreateBookingRequest request = new CreateBookingRequest(
				1L,
				LocalDate.of(2026, 7, 20),
				10L,
				"Customer",
				"+84901234567",
				null);

		BusinessException exception = catchThrowableOfType(
				() -> service.create(request),
				BusinessException.class);

		assertThat(exception.getCode()).isEqualTo("INVALID_BOOKING_DATE");
		verifyNoInteractions(
				bookingRepository,
				historyRepository,
				fieldRepository,
				userRepository,
				slotResolver,
				conflictService,
				currentUserProvider,
				eventPublisher);
	}
}
