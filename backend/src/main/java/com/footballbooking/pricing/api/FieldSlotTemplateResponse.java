package com.footballbooking.pricing.api;

import java.math.BigDecimal;
import java.time.LocalTime;

import com.footballbooking.pricing.domain.FieldSlotTemplate;

public record FieldSlotTemplateResponse(
		Long id,
		LocalTime startTime,
		LocalTime endTime,
		int durationMinutes,
		BigDecimal priceAmount,
		boolean bookable,
		int displayOrder,
		long version) {

	public static FieldSlotTemplateResponse from(FieldSlotTemplate template) {
		return new FieldSlotTemplateResponse(
				template.getId(),
				template.getStartTime(),
				template.getEndTime(),
				template.getPlan().getDurationMinutes(),
				template.getPriceAmount(),
				template.isBookable(),
				template.getDisplayOrder(),
				template.getVersion());
	}
}
