package com.footballbooking.auth.api;

import java.time.Instant;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;

public record UserResponse(
		Long id,
		String email,
		String fullName,
		String phone,
		UserRole role,
		UserStatus status,
		Instant createdAt) {

	public static UserResponse from(User user) {
		return new UserResponse(
				user.getId(),
				user.getEmail(),
				user.getFullName(),
				user.getPhone(),
				user.getRole(),
				user.getStatus(),
				user.getCreatedAt());
	}
}
