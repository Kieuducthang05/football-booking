package com.footballbooking.booking.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.AvailabilitySlotResponse;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.booking.infrastructure.OccupiedBookingInterval;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.application.FieldSlotResolutionService;
import com.footballbooking.pricing.application.ResolvedFieldSlot;
import com.footballbooking.pricing.application.ResolvedFieldSlotSchedule;
import com.footballbooking.stadium.domain.StadiumStatus;

@Service
public class FieldAvailabilityService {

	private final FieldRepository fieldRepository;
	private final FieldSlotResolutionService slotResolutionService;
	private final BookingConflictService bookingConflictService;
	private final Clock clock;

	public FieldAvailabilityService(
			FieldRepository fieldRepository,
			FieldSlotResolutionService slotResolutionService,
			BookingConflictService bookingConflictService,
			Clock clock) {
		this.fieldRepository = fieldRepository;
		this.slotResolutionService = slotResolutionService;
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

		ResolvedFieldSlotSchedule fixedSchedule = slotResolutionService.resolve(fieldId, date);
		if (fixedSchedule == null) {
			return List.of();
		}
		return fixedAvailability(fieldId, date, fixedSchedule);
	}

	void validateDate(LocalDate date) {
		if (date == null || date.isBefore(LocalDate.now(
				clock.withZone(BookingTemporalSnapshot.BUSINESS_ZONE)))) {
			throw new BusinessException(
					"INVALID_AVAILABILITY_DATE",
					"Availability date must be today or in the future",
					HttpStatus.BAD_REQUEST);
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

	private List<AvailabilitySlotResponse> fixedAvailability(
			Long fieldId,
			LocalDate date,
			ResolvedFieldSlotSchedule schedule) {
		if (schedule.slots().isEmpty()) {
			return List.of();
		}
		LocalTime earliest = schedule.slots().stream()
				.map(ResolvedFieldSlot::startTime)
				.min(LocalTime::compareTo)
				.orElseThrow();
		LocalTime latest = schedule.slots().stream()
				.map(ResolvedFieldSlot::endTime)
				.max(LocalTime::compareTo)
				.orElseThrow();
		List<OccupiedBookingInterval> occupied = bookingConflictService.findOccupyingIntervals(
				fieldId,
				date,
				earliest,
				latest);
		Clock businessClock = clock.withZone(BookingTemporalSnapshot.BUSINESS_ZONE);
		LocalDate today = LocalDate.now(businessClock);
		LocalTime now = LocalTime.now(businessClock);
		return schedule.slots().stream()
				.map(slot -> {
					SlotAvailabilityStatus status = slot.businessStatus();
					if (status == SlotAvailabilityStatus.AVAILABLE
							&& date.equals(today)
							&& !slot.startTime().isAfter(now)) {
						status = SlotAvailabilityStatus.UNAVAILABLE;
					}
					else if (status == SlotAvailabilityStatus.AVAILABLE
							&& isOccupied(slot.startTime(), slot.endTime(), occupied)) {
						status = SlotAvailabilityStatus.BOOKED;
					}
					return new AvailabilitySlotResponse(
							slot.slotTemplateId(),
							date,
							slot.startTime(),
							slot.endTime(),
							slot.durationMinutes(),
							slot.priceAmount(),
							status);
				})
				.toList();
	}
}
