package com.footballbooking.admin.api;

import com.footballbooking.user.domain.UserStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ChangeUserStatusRequest(
		@NotNull UserStatus status,
		@Size(max = 1000) String reason) {
}
