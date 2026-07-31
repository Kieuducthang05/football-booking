package com.footballbooking.pricing.application;

import java.time.LocalDate;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldStatus;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.pricing.domain.FieldSlotPlanStatus;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotTemplateRepository;
import com.footballbooking.stadium.domain.StadiumStatus;

@Service
public class FixedSlotBookingResolver {

	private final FieldRepository fieldRepository;
	private final FieldSlotPlanRepository slotPlanRepository;
	private final FieldSlotTemplateRepository slotTemplateRepository;
	private final FieldSlotResolutionService slotResolutionService;

	public FixedSlotBookingResolver(
			FieldRepository fieldRepository,
			FieldSlotPlanRepository slotPlanRepository,
			FieldSlotTemplateRepository slotTemplateRepository,
			FieldSlotResolutionService slotResolutionService) {
		this.fieldRepository = fieldRepository;
		this.slotPlanRepository = slotPlanRepository;
		this.slotTemplateRepository = slotTemplateRepository;
		this.slotResolutionService = slotResolutionService;
	}

	@Transactional(readOnly = true)
	public FixedSlotBookingSnapshot resolve(
			Long fieldId,
			LocalDate bookingDate,
			Long slotTemplateId) {
		if (bookingDate == null || slotTemplateId == null) {
			throw new BusinessException(
					"SLOT_NOT_FOUND",
					"A fixed-slot booking requires a slot template",
					HttpStatus.BAD_REQUEST);
		}
		Field field = fieldRepository.findByIdAndStatus(fieldId, FieldStatus.ACTIVE)
				.filter(candidate -> candidate.getStadium().getStatus() == StadiumStatus.ACTIVE)
				.orElseThrow(() -> new BusinessException(
						"FIELD_NOT_AVAILABLE",
						"The requested field is not available",
						HttpStatus.CONFLICT));
		ResolvedFieldSlotSchedule schedule = slotResolutionService.resolve(fieldId, bookingDate);
		if (schedule == null) {
			String code = slotPlanRepository.existsByFieldIdAndStatus(
					fieldId,
					FieldSlotPlanStatus.PUBLISHED)
							? "SLOT_PLAN_NOT_ACTIVE"
							: "SLOT_NOT_FOUND";
			throw new BusinessException(
					code,
					"No published slot plan applies to the requested date",
					HttpStatus.CONFLICT);
		}
		ResolvedFieldSlot resolved = schedule.slots().stream()
				.filter(slot -> slot.slotTemplateId().equals(slotTemplateId))
				.findFirst()
				.orElseThrow(() -> new BusinessException(
						"SLOT_NOT_FOUND",
						"The slot template does not belong to the applicable field plan",
						HttpStatus.NOT_FOUND));
		requireAvailable(resolved.businessStatus());
		FieldSlotTemplate template = slotTemplateRepository.findByIdAndFieldId(
				slotTemplateId,
				field.getId())
				.orElseThrow(() -> new BusinessException(
						"SLOT_NOT_FOUND",
						"Slot template not found",
						HttpStatus.NOT_FOUND));
		return new FixedSlotBookingSnapshot(
				template,
				resolved.startTime(),
				resolved.endTime(),
				resolved.durationMinutes(),
				resolved.priceAmount());
	}

	private void requireAvailable(SlotAvailabilityStatus status) {
		if (status == SlotAvailabilityStatus.AVAILABLE) {
			return;
		}
		String code = switch (status) {
			case BLOCKED -> "SLOT_BLOCKED";
			case MAINTENANCE -> "SLOT_MAINTENANCE";
			case CLOSED -> "SLOT_CLOSED";
			default -> "SLOT_NOT_AVAILABLE";
		};
		throw new BusinessException(
				code,
				"The requested slot is not available",
				HttpStatus.CONFLICT);
	}
}
