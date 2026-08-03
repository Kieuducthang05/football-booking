package com.footballbooking.owner.application;

public record StadiumApplicationSubmittedEvent(
		Long applicationId,
		Long userId,
		String businessName) {
}
