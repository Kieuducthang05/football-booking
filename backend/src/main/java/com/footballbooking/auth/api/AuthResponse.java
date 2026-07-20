package com.footballbooking.auth.api;

public record AuthResponse(
		String accessToken,
		String refreshToken,
		String tokenType,
		long expiresIn,
		UserResponse user) {

	@Override
	public String toString() {
		return "AuthResponse[accessToken=[REDACTED], refreshToken=[REDACTED], tokenType=" + tokenType
				+ ", expiresIn=" + expiresIn + ", user=" + user + "]";
	}
}
