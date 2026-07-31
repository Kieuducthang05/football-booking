package com.footballbooking.pricing.application;

import java.util.List;

public record ResolvedFieldSlotSchedule(
		Long planId,
		List<ResolvedFieldSlot> slots) {
}
