package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;

import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlanStatus;

public record FieldSlotPlanSummaryResponse(
		Long id,
		Long fieldId,
		String name,
		int durationMinutes,
		int breakMinutes,
		LocalDate effectiveFrom,
		LocalDate effectiveTo,
		FieldSlotPlanStatus status,
		Set<DayOfWeek> days,
		int slotCount,
		BigDecimal minPrice,
		BigDecimal maxPrice,
		long version) {

	public static FieldSlotPlanSummaryResponse from(FieldSlotPlan plan) {
		BigDecimal minPrice = plan.getTemplates().stream()
				.map(template -> template.getPriceAmount())
				.min(BigDecimal::compareTo)
				.orElse(null);
		BigDecimal maxPrice = plan.getTemplates().stream()
				.map(template -> template.getPriceAmount())
				.max(BigDecimal::compareTo)
				.orElse(null);
		return new FieldSlotPlanSummaryResponse(
				plan.getId(),
				plan.getField().getId(),
				plan.getName(),
				plan.getDurationMinutes(),
				plan.getBreakMinutes(),
				plan.getEffectiveFrom(),
				plan.getEffectiveTo(),
				plan.getStatus(),
				plan.getDayValues(),
				plan.getTemplates().size(),
				minPrice,
				maxPrice,
				plan.getVersion());
	}
}
