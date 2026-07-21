package com.footballbooking.owner.application;

public record OwnerRequestSubmittedEvent(
		Long requestId,
		Long userId,
		String businessName) {
}
