package com.footballbooking.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshTokenRequest(@NotBlank @Size(max = 1024) String refreshToken) {

	@Override
	public String toString() {
		return "RefreshTokenRequest[refreshToken=[REDACTED]]";
	}
}
