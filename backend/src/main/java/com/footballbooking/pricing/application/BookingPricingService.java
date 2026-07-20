package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldPrice;
import com.footballbooking.pricing.domain.FieldPriceStatus;
import com.footballbooking.pricing.domain.StadiumOperatingHours;
import com.footballbooking.pricing.infrastructure.FieldPriceRepository;
import com.footballbooking.pricing.infrastructure.StadiumOperatingHoursRepository;
import com.footballbooking.stadium.domain.StadiumStatus;

@Service
public class BookingPricingService {

	private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

	private final FieldRepository fieldRepository;
	private final StadiumOperatingHoursRepository operatingHoursRepository;
	private final FieldPriceRepository fieldPriceRepository;

	public BookingPricingService(
			FieldRepository fieldRepository,
			StadiumOperatingHoursRepository operatingHoursRepository,
			FieldPriceRepository fieldPriceRepository) {
		this.fieldRepository = fieldRepository;
		this.operatingHoursRepository = operatingHoursRepository;
		this.fieldPriceRepository = fieldPriceRepository;
	}

	@Transactional(readOnly = true)
	public BookingPriceSnapshot createSnapshot(
			Long fieldId,
			LocalDate bookingDate,
			LocalTime startTime,
			LocalTime endTime) {
		if (bookingDate == null || startTime == null || endTime == null || !startTime.isBefore(endTime)) {
			throw new BusinessException(
					"INVALID_BOOKING_TIME",
					"Booking start time must be before end time",
					HttpStatus.BAD_REQUEST);
		}

		Field field = fieldRepository.findByIdAndStatus(fieldId, FieldStatus.ACTIVE)
				.filter(candidate -> candidate.getStadium().getStatus() == StadiumStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
		StadiumOperatingHours operatingHours = operatingHoursRepository
				.findByStadiumIdAndDayOfWeek(field.getStadium().getId(), bookingDate.getDayOfWeek())
				.orElseThrow(this::outsideOperatingHours);
		if (operatingHours.isClosed()
				|| startTime.isBefore(operatingHours.getOpenTime())
				|| endTime.isAfter(operatingHours.getCloseTime())) {
			throw outsideOperatingHours();
		}

		FieldPrice price = fieldPriceRepository.findAllByFieldIdAndDayOfWeekAndStatus(
				fieldId,
				bookingDate.getDayOfWeek(),
				FieldPriceStatus.ACTIVE)
				.stream()
				.filter(candidate -> candidate.isEffectiveOn(bookingDate))
				.filter(candidate -> candidate.contains(startTime, endTime))
				.findFirst()
				.orElseThrow(() -> new BusinessException(
						"PRICE_NOT_CONFIGURED",
						"No active price rule covers the requested booking time",
						HttpStatus.CONFLICT));

		long durationMinutes = Duration.between(startTime, endTime).toMinutes();
		BigDecimal totalPrice = price.getPricePerHour()
				.multiply(BigDecimal.valueOf(durationMinutes))
				.divide(MINUTES_PER_HOUR, 2, RoundingMode.HALF_UP);
		return new BookingPriceSnapshot(
				price.getId(),
				price.getPricePerHour().setScale(2, RoundingMode.HALF_UP),
				totalPrice);
	}

	private BusinessException outsideOperatingHours() {
		return new BusinessException(
				"OUTSIDE_OPERATING_HOURS",
				"The requested booking time is outside stadium operating hours",
				HttpStatus.CONFLICT);
	}
}
