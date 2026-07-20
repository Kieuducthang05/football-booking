package com.footballbooking.owner.application;

import com.footballbooking.owner.domain.OwnerRequestStatus;

public record OwnerRequestDecisionEvent(
		Long requestId,
		Long userId,
		OwnerRequestStatus status,
		String rejectionReason) {
}
