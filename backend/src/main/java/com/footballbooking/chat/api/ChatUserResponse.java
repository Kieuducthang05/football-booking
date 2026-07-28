package com.footballbooking.chat.api;

import com.footballbooking.user.domain.User;
import com.footballbooking.user.domain.UserRole;

public record ChatUserResponse(
		Long id,
		String fullName,
		String avatarUrl,
		UserRole role,
		boolean online) {

	public static ChatUserResponse from(User user, boolean online) {
		return new ChatUserResponse(
				user.getId(),
				user.getFullName(),
				user.getAvatarUrl(),
				user.getRole(),
				online);
	}
}
