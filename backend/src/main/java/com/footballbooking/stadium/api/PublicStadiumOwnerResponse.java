package com.footballbooking.stadium.api;

import com.footballbooking.user.domain.User;

public record PublicStadiumOwnerResponse(
		Long id,
		String fullName,
		String avatarUrl) {

	public static PublicStadiumOwnerResponse from(User owner) {
		return new PublicStadiumOwnerResponse(
				owner.getId(),
				owner.getFullName(),
				owner.getAvatarUrl());
	}
}
