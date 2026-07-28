package com.footballbooking.safety.application.event;

public record UserBlockChangedEvent(
		Long blockerId,
		Long blockedUserId,
		boolean blocked) {
}
