package com.footballbooking.pricing.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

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

class BookingPricingServiceTests {

	@Test
	void calculatesAStableSnapshotForPartialHours() {
		FieldRepository fieldRepository = mock(FieldRepository.class);
		StadiumOperatingHoursRepository hoursRepository = mock(StadiumOperatingHoursRepository.class);
		FieldPriceRepository priceRepository = mock(FieldPriceRepository.class);
		BookingPricingService service = new BookingPricingService(
				fieldRepository,
				hoursRepository,
				priceRepository);
		LocalDate date = LocalDate.of(2026, 7, 21);
		LocalTime start = LocalTime.of(9, 0);
		LocalTime end = LocalTime.of(10, 30);

		Field field = mock(Field.class);
		Stadium stadium = mock(Stadium.class);
		StadiumOperatingHours hours = mock(StadiumOperatingHours.class);
		FieldPrice price = mock(FieldPrice.class);
		when(field.getStadium()).thenReturn(stadium);
		when(stadium.getId()).thenReturn(10L);
		when(stadium.getStatus()).thenReturn(StadiumStatus.ACTIVE);
		when(fieldRepository.findByIdAndStatus(7L, FieldStatus.ACTIVE)).thenReturn(Optional.of(field));
		when(hoursRepository.findByStadiumIdAndDayOfWeek(10L, date.getDayOfWeek()))
				.thenReturn(Optional.of(hours));
		when(hours.isClosed()).thenReturn(false);
		when(hours.getOpenTime()).thenReturn(LocalTime.of(6, 0));
		when(hours.getCloseTime()).thenReturn(LocalTime.of(22, 0));
		when(price.isEffectiveOn(date)).thenReturn(true);
		when(price.contains(start, end)).thenReturn(true);
		when(price.getId()).thenReturn(99L);
		when(price.getPricePerHour()).thenReturn(new BigDecimal("120000.00"));
		when(priceRepository.findAllByFieldIdAndDayOfWeekAndStatus(
				7L,
				date.getDayOfWeek(),
				FieldPriceStatus.ACTIVE)).thenReturn(List.of(price));

		BookingPriceSnapshot snapshot = service.createSnapshot(7L, date, start, end);

		assertThat(snapshot.fieldPriceId()).isEqualTo(99L);
		assertThat(snapshot.unitPrice()).isEqualByComparingTo("120000.00");
		assertThat(snapshot.totalPrice()).isEqualByComparingTo("180000.00");
	}
}
