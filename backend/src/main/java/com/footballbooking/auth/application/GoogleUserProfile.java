package com.footballbooking.auth.application;

public record GoogleUserProfile(
		String subject,
		String email,
		String fullName,
		String avatarUrl,
		boolean emailAuthoritative) {
}
