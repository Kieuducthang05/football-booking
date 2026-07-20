package com.footballbooking.booking.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.AvailabilitySlotResponse;
import com.footballbooking.booking.infrastructure.OccupiedBookingInterval;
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
public class FieldAvailabilityService {

	private static final Duration SLOT_DURATION = Duration.ofHours(1);
	private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);

	private final FieldRepository fieldRepository;
	private final StadiumOperatingHoursRepository operatingHoursRepository;
	private final FieldPriceRepository fieldPriceRepository;
	private final BookingConflictService bookingConflictService;
	private final Clock clock;

	public FieldAvailabilityService(
			FieldRepository fieldRepository,
			StadiumOperatingHoursRepository operatingHoursRepository,
			FieldPriceRepository fieldPriceRepository,
			BookingConflictService bookingConflictService,
			Clock clock) {
		this.fieldRepository = fieldRepository;
		this.operatingHoursRepository = operatingHoursRepository;
		this.fieldPriceRepository = fieldPriceRepository;
		this.bookingConflictService = bookingConflictService;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<AvailabilitySlotResponse> getAvailability(Long fieldId, LocalDate date) {
		validateDate(date);
		Field field = fieldRepository.findById(fieldId)
				.orElseThrow(() -> new ResourceNotFoundException("Field not found"));
		if (field.getStatus() != FieldStatus.ACTIVE
				|| field.getStadium().getStatus() != StadiumStatus.ACTIVE) {
			return List.of();
		}

		StadiumOperatingHours operatingHours = operatingHoursRepository
				.findByStadiumIdAndDayOfWeek(field.getStadium().getId(), date.getDayOfWeek())
				.orElse(null);
		if (operatingHours == null || operatingHours.isClosed()) {
			return List.of();
		}

		List<FieldPrice> prices = fieldPriceRepository.findAllByFieldIdAndDayOfWeekAndStatus(
				fieldId,
				date.getDayOfWeek(),
				FieldPriceStatus.ACTIVE)
				.stream()
				.filter(price -> price.isEffectiveOn(date))
				.sorted(Comparator.comparing(FieldPrice::getStartTime))
				.toList();
		if (prices.isEmpty()) {
			return List.of();
		}

		List<OccupiedBookingInterval> occupiedIntervals = bookingConflictService.findOccupyingIntervals(
				fieldId,
				date,
				operatingHours.getOpenTime(),
				operatingHours.getCloseTime());
		List<AvailabilitySlotResponse> slots = new ArrayList<>();
		for (FieldPrice price : prices) {
			appendSlots(slots, price, operatingHours, occupiedIntervals);
		}
		return List.copyOf(slots);
	}

	private void validateDate(LocalDate date) {
		if (date == null || date.isBefore(LocalDate.now(clock))) {
			throw new BusinessException(
					"INVALID_AVAILABILITY_DATE",
					"Availability date must be today or in the future",
					HttpStatus.BAD_REQUEST);
		}
	}

	private void appendSlots(
			List<AvailabilitySlotResponse> slots,
			FieldPrice price,
			StadiumOperatingHours operatingHours,
			List<OccupiedBookingInterval> occupiedIntervals) {
		LocalTime rangeStart = latest(price.getStartTime(), operatingHours.getOpenTime());
		LocalTime rangeEnd = earliest(price.getEndTime(), operatingHours.getCloseTime());
		if (!rangeStart.isBefore(rangeEnd)) {
			return;
		}

		LocalTime slotStart = rangeStart;
		while (slotStart.isBefore(rangeEnd)) {
			LocalTime candidateEnd = slotStart.plus(SLOT_DURATION);
			LocalTime slotEnd = candidateEnd.isAfter(rangeEnd) ? rangeEnd : candidateEnd;
			if (!isOccupied(slotStart, slotEnd, occupiedIntervals)) {
				slots.add(toResponse(slotStart, slotEnd, price.getPricePerHour()));
			}
			slotStart = slotEnd;
		}
	}

	private boolean isOccupied(
			LocalTime slotStart,
			LocalTime slotEnd,
			List<OccupiedBookingInterval> occupiedIntervals) {
		return occupiedIntervals.stream().anyMatch(interval -> BookingConflictService.overlaps(
				interval.startTime(),
				interval.endTime(),
				slotStart,
				slotEnd));
	}

	private AvailabilitySlotResponse toResponse(
			LocalTime startTime,
			LocalTime endTime,
			BigDecimal pricePerHour) {
		long durationMinutes = Duration.between(startTime, endTime).toMinutes();
		BigDecimal unitPrice = pricePerHour.setScale(2, RoundingMode.HALF_UP);
		BigDecimal totalPrice = unitPrice
				.multiply(BigDecimal.valueOf(durationMinutes))
				.divide(MINUTES_PER_HOUR, 2, RoundingMode.HALF_UP);
		return new AvailabilitySlotResponse(startTime, endTime, unitPrice, totalPrice);
	}

	private LocalTime latest(LocalTime first, LocalTime second) {
		return first.isAfter(second) ? first : second;
	}

	private LocalTime earliest(LocalTime first, LocalTime second) {
		return first.isBefore(second) ? first : second;
	}
}
