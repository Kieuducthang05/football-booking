package com.footballbooking.user.api;

import java.time.Instant;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;

public record ProfileResponse(
		Long id,
		String email,
		String fullName,
		String phone,
		String avatarUrl,
		UserRole role,
		UserStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static ProfileResponse from(User user) {
		return new ProfileResponse(
				user.getId(),
				user.getEmail(),
				user.getFullName(),
				user.getPhone(),
				user.getAvatarUrl(),
				user.getRole(),
				user.getStatus(),
				user.getCreatedAt(),
				user.getUpdatedAt());
	}
}
