package com.footballbooking.community.api;

import com.footballbooking.community.domain.CommunityContentStatus;

public record CommunityModerationResponse(
		String targetType,
		Long targetId,
		CommunityContentStatus status) {
}
