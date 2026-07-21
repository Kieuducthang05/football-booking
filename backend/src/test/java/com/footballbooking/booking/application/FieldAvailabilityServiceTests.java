package com.footballbooking.booking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.footballbooking.booking.api.AvailabilitySlotResponse;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;

class FieldAvailabilityServiceTests {

	@Test
	void buildsHourlySlotsAndPricesWithoutOccupiedIntervals() {
		FieldRepository fieldRepository = mock(FieldRepository.class);
		StadiumOperatingHoursRepository hoursRepository = mock(StadiumOperatingHoursRepository.class);
		FieldPriceRepository priceRepository = mock(FieldPriceRepository.class);
		BookingConflictService conflictService = mock(BookingConflictService.class);
		Clock clock = Clock.fixed(Instant.parse("2026-07-21T00:00:00Z"), ZoneOffset.UTC);
		FieldAvailabilityService service = new FieldAvailabilityService(
				fieldRepository,
				hoursRepository,
				priceRepository,
				conflictService,
				clock);

		LocalDate date = LocalDate.of(2026, 7, 21);
		Field field = mock(Field.class);
		Stadium stadium = mock(Stadium.class);
		StadiumOperatingHours hours = mock(StadiumOperatingHours.class);
		FieldPrice price = mock(FieldPrice.class);
		when(field.getStatus()).thenReturn(FieldStatus.ACTIVE);
		when(field.getStadium()).thenReturn(stadium);
		when(stadium.getId()).thenReturn(4L);
		when(stadium.getStatus()).thenReturn(StadiumStatus.ACTIVE);
		when(fieldRepository.findById(8L)).thenReturn(Optional.of(field));
		when(hoursRepository.findByStadiumIdAndDayOfWeek(4L, date.getDayOfWeek()))
				.thenReturn(Optional.of(hours));
		when(hours.isClosed()).thenReturn(false);
		when(hours.getOpenTime()).thenReturn(LocalTime.of(8, 0));
		when(hours.getCloseTime()).thenReturn(LocalTime.of(10, 0));
		when(price.isEffectiveOn(date)).thenReturn(true);
		when(price.getStartTime()).thenReturn(LocalTime.of(8, 0));
		when(price.getEndTime()).thenReturn(LocalTime.of(10, 0));
		when(price.getPricePerHour()).thenReturn(new BigDecimal("100000.00"));
		when(priceRepository.findAllByFieldIdAndDayOfWeekAndStatus(
				8L,
				date.getDayOfWeek(),
				FieldPriceStatus.ACTIVE)).thenReturn(List.of(price));
		when(conflictService.findOccupyingIntervals(
				8L,
				date,
				LocalTime.of(8, 0),
				LocalTime.of(10, 0))).thenReturn(List.of());

		List<AvailabilitySlotResponse> slots = service.getAvailability(8L, date);

		assertThat(slots).hasSize(2);
		assertThat(slots).extracting(AvailabilitySlotResponse::totalPrice)
				.allSatisfy(total -> assertThat(total).isEqualByComparingTo("100000.00"));
	}
}
