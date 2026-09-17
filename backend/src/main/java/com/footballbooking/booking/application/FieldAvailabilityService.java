package com.footballbooking.booking.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.api.AvailabilitySlotResponse;
import com.footballbooking.booking.domain.BookingTemporalSnapshot;
import com.footballbooking.booking.infrastructure.BookingAvailabilityRepository;
import com.footballbooking.booking.infrastructure.FixedSlotAvailabilityCandidate;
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
	private final BookingAvailabilityRepository bookingAvailabilityRepository;
	private final Clock clock;

	public FieldAvailabilityService(
			FieldRepository fieldRepository,
			FieldSlotResolutionService slotResolutionService,
			BookingAvailabilityRepository bookingAvailabilityRepository,
			Clock clock) {
		this.fieldRepository = fieldRepository;
		this.slotResolutionService = slotResolutionService;
		this.bookingAvailabilityRepository = bookingAvailabilityRepository;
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

	private List<AvailabilitySlotResponse> fixedAvailability(
			Long fieldId,
			LocalDate date,
			ResolvedFieldSlotSchedule schedule) {
		if (schedule.slots().isEmpty()) {
			return List.of();
		}
		List<FixedSlotAvailabilityCandidate> candidates = schedule.slots().stream()
				.map(slot -> {
					BookingTemporalSnapshot.ResolvedInterval interval =
							BookingTemporalSnapshot.resolveFixedSlotInterval(
									date,
									slot.startTime(),
									slot.endTime());
					return new FixedSlotAvailabilityCandidate(
							slot.slotTemplateId(),
							interval.startAt(),
							interval.endAt());
				})
				.toList();
		Set<Long> availableTemplateIds =
				bookingAvailabilityRepository.findAvailableCanonicalSlotTemplateIds(
						fieldId,
						date,
						candidates);
		Clock businessClock = clock.withZone(BookingTemporalSnapshot.BUSINESS_ZONE);
		LocalDate today = LocalDate.now(businessClock);
		LocalTime now = LocalTime.now(businessClock);
		return schedule.slots().stream()
				.map(slot -> {
					boolean canonicallyAvailable =
							availableTemplateIds.contains(slot.slotTemplateId());
					SlotAvailabilityStatus status = canonicallyAvailable
							? unoccupiedBusinessStatus(slot)
							: occupiedPresentationStatus(slot);
					if (status == SlotAvailabilityStatus.AVAILABLE
							&& date.equals(today)
							&& !slot.startTime().isAfter(now)) {
						status = SlotAvailabilityStatus.UNAVAILABLE;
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

	private SlotAvailabilityStatus unoccupiedBusinessStatus(ResolvedFieldSlot slot) {
		return slot.businessStatus() == SlotAvailabilityStatus.AVAILABLE
				? SlotAvailabilityStatus.AVAILABLE
				: slot.templateStatus();
	}

	private SlotAvailabilityStatus occupiedPresentationStatus(ResolvedFieldSlot slot) {
		return slot.businessStatus() == SlotAvailabilityStatus.AVAILABLE
				? SlotAvailabilityStatus.BOOKED
				: slot.businessStatus();
	}
}
