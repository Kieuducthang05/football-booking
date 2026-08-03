package com.footballbooking.owner.application;

import com.footballbooking.owner.domain.StadiumApplicationStatus;

public record StadiumApplicationDecisionEvent(
		Long applicationId,
		Long userId,
		StadiumApplicationStatus status,
		String rejectionReason) {
}
