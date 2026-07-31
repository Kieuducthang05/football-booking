package com.footballbooking.pricing.api;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import com.footballbooking.pricing.domain.FieldSlotPlan;
import com.footballbooking.pricing.domain.FieldSlotPlanStatus;

public record FieldSlotPlanDetailResponse(
		Long id,
		Long fieldId,
		Long sourcePlanId,
		String name,
		int durationMinutes,
		int breakMinutes,
		LocalTime windowStartTime,
		LocalTime windowEndTime,
		LocalDate effectiveFrom,
		LocalDate effectiveTo,
		FieldSlotPlanStatus status,
		Set<DayOfWeek> days,
		List<FieldSlotTemplateResponse> slots,
		Instant createdAt,
		Instant updatedAt,
		long version) {

	public static FieldSlotPlanDetailResponse from(FieldSlotPlan plan) {
		return new FieldSlotPlanDetailResponse(
				plan.getId(),
				plan.getField().getId(),
				plan.getSourcePlan() == null ? null : plan.getSourcePlan().getId(),
				plan.getName(),
				plan.getDurationMinutes(),
				plan.getBreakMinutes(),
				plan.getWindowStartTime(),
				plan.getWindowEndTime(),
				plan.getEffectiveFrom(),
				plan.getEffectiveTo(),
				plan.getStatus(),
				plan.getDayValues(),
				plan.getTemplates().stream().map(FieldSlotTemplateResponse::from).toList(),
				plan.getCreatedAt(),
				plan.getUpdatedAt(),
				plan.getVersion());
	}
}
