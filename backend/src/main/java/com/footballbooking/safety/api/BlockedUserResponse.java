package com.footballbooking.safety.api;

import java.time.Instant;

import com.footballbooking.user.domain.UserRole;

public record BlockedUserResponse(
		Long userId,
		String fullName,
		String avatarUrl,
		UserRole role,
		Instant blockedAt) {
}
