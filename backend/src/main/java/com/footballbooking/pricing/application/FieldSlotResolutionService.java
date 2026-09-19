package com.footballbooking.pricing.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.pricing.domain.FieldSlotOverride;
import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlanStatus;
import com.footballbooking.pricing.domain.FieldSlotTemplate;
import com.footballbooking.pricing.domain.SlotAvailabilityStatus;
import com.footballbooking.pricing.domain.SlotOverrideScope;
import com.footballbooking.pricing.infrastructure.FieldSlotOverrideRepository;
import com.footballbooking.pricing.infrastructure.FieldSlotPlanRepository;

@Service
public class FieldSlotResolutionService {

	private final FieldSlotPlanRepository planRepository;
	private final FieldSlotOverrideRepository overrideRepository;

	public FieldSlotResolutionService(
			FieldSlotPlanRepository planRepository,
			FieldSlotOverrideRepository overrideRepository) {
		this.planRepository = planRepository;
		this.overrideRepository = overrideRepository;
	}

	@Transactional(readOnly = true)
	public ResolvedFieldSlotSchedule resolve(Long fieldId, LocalDate date) {
		List<FieldSlotPlan> plans = planRepository.findApplicablePlans(
				fieldId,
				date,
				date.getDayOfWeek(),
				FieldSlotPlanStatus.PUBLISHED);
		if (plans.size() > 1) {
			throw new BusinessException(
					"SLOT_PLAN_CONFLICT",
					"Multiple published slot plans apply to the requested date",
					HttpStatus.CONFLICT);
		}
		if (plans.isEmpty()) {
			return null;
		}

		FieldSlotPlan plan = plans.getFirst();
		List<FieldSlotOverride> overrides = overrideRepository
				.findAllByFieldIdAndSpecificDateAndDeletedAtIsNullOrderByIdAsc(
						fieldId, date);
		FieldSlotOverride fullDay = overrides.stream()
				.filter(override -> override.getScope() == SlotOverrideScope.FULL_DAY)
				.findFirst()
				.orElse(null);
		Map<Long, FieldSlotOverride> slotOverrides = overrides.stream()
				.filter(override -> override.getScope() == SlotOverrideScope.SLOT)
				.collect(Collectors.toMap(
						override -> override.getSlotTemplate().getId(),
						Function.identity()));

		List<ResolvedFieldSlot> slots = plan.getTemplates().stream()
				.map(template -> resolve(template, fullDay, slotOverrides.get(template.getId())))
				.toList();
		return new ResolvedFieldSlotSchedule(plan.getId(), slots);
	}

	private ResolvedFieldSlot resolve(
			FieldSlotTemplate template,
			FieldSlotOverride fullDay,
			FieldSlotOverride slotOverride) {
		SlotAvailabilityStatus templateStatus = template.isBookable()
				? SlotAvailabilityStatus.AVAILABLE
				: SlotAvailabilityStatus.BLOCKED;
		SlotAvailabilityStatus status = templateStatus;
		BigDecimal price = template.getPriceAmount();

		FieldSlotOverride selectedOverride = fullDay != null ? fullDay : slotOverride;
		if (selectedOverride != null) {
			status = selectedOverride.getAvailabilityStatus();
			if (selectedOverride.getOverridePrice() != null) {
				price = selectedOverride.getOverridePrice();
			}
		}
		return new ResolvedFieldSlot(
				template.getId(),
				template.getStartTime(),
				template.getEndTime(),
				template.getPlan().getDurationMinutes(),
				price,
				templateStatus,
				status);
	}
}
