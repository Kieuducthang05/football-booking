package com.footballbooking.admin.api;

import java.time.Instant;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;
import com.footballbooking.user.domain.UserStatus;

public record AdminUserResponse(
		Long id,
		String email,
		String phone,
		String fullName,
		UserRole role,
		UserStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static AdminUserResponse from(User user) {
		return new AdminUserResponse(
				user.getId(),
				user.getEmail(),
				user.getPhone(),
				user.getFullName(),
				user.getRole(),
				user.getStatus(),
				user.getCreatedAt(),
				user.getUpdatedAt());
	}
}
