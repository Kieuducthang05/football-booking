package com.footballbooking.pricing.api;

import java.util.List;

public record SlotPlanPreviewResponse(
		List<GeneratedSlotResponse> slots,
		int remainingMinutes,
		List<String> warnings) {
}
