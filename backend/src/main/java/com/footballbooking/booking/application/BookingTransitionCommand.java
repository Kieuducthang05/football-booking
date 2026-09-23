package com.footballbooking.booking.application;

import java.util.Objects;

import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.domain.BookingTransitionActor;
import com.footballbooking.booking.domain.BookingTransitionSource;
import com.footballbooking.user.domain.User;

record BookingTransitionCommand(
		BookingStatus targetStatus,
		BookingTransitionActor actorType,
		BookingTransitionSource source,
		User actor,
		String reason,
		String correlationId) {

	BookingTransitionCommand {
		Objects.requireNonNull(targetStatus, "targetStatus");
		Objects.requireNonNull(actorType, "actorType");
		Objects.requireNonNull(source, "source");
		reason = requireText(reason, "reason", 1000);
		correlationId = requireText(correlationId, "correlationId", 128);
		if (actorType == BookingTransitionActor.SYSTEM && actor != null) {
			throw new IllegalArgumentException("SYSTEM transition must not claim a user actor");
		}
		if (actorType != BookingTransitionActor.SYSTEM && actor == null) {
			throw new IllegalArgumentException("User transition requires an actor");
		}
	}

	private static String requireText(String value, String field, int maximumLength) {
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException(field + " is required");
		}
		String normalized = value.trim().replaceAll("\\s+", " ");
		if (normalized.length() > maximumLength) {
			throw new IllegalArgumentException(field + " is too long");
		}
		return normalized;
	}
}
