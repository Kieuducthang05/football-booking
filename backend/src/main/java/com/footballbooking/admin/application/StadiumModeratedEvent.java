package com.footballbooking.admin.application;

import com.footballbooking.stadium.domain.StadiumStatus;

public record StadiumModeratedEvent(
		Long stadiumId,
		Long ownerId,
		String stadiumName,
		StadiumStatus status,
		String reason) {
}
