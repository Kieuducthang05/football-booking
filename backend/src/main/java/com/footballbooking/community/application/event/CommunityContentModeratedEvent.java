package com.footballbooking.community.application.event;

import com.footballbooking.community.domain.CommunityContentStatus;

public record CommunityContentModeratedEvent(
		Long recipientId,
		Long postId,
		String targetType,
		Long targetId,
		CommunityContentStatus status,
		String reason) {
}
