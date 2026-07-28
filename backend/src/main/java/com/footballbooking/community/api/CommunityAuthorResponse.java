package com.footballbooking.community.api;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

public record CommunityAuthorResponse(
		Long id,
		String fullName,
		String avatarUrl,
		UserRole role) {

	public static CommunityAuthorResponse from(User user) {
		return new CommunityAuthorResponse(
				user.getId(),
				user.getFullName(),
				user.getAvatarUrl(),
				user.getRole());
	}
}
