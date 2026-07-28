package com.footballbooking.chat.api;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

public record ChatUserSearchResponse(
		Long id,
		String fullName,
		String avatarUrl,
		UserRole role) {

	public static ChatUserSearchResponse from(User user) {
		return new ChatUserSearchResponse(
				user.getId(),
				user.getFullName(),
				user.getAvatarUrl(),
				user.getRole());
	}
}
