package com.footballbooking.community.api;

import java.time.Instant;
import java.util.List;

import com.footballbooking.community.domain.CommunityContentStatus;
import com.footballbooking.community.domain.PostReactionType;
import com.footballbooking.community.domain.PostVisibility;

public record PostResponse(
		Long id,
		CommunityAuthorResponse author,
		String body,
		List<CommunityMediaResponse> media,
		PostVisibility visibility,
		CommunityContentStatus status,
		Instant createdAt,
		Instant editedAt,
		ReactionSummaryResponse reactionSummary,
		PostReactionType myReaction,
		int commentCount,
		int shareCount,
		SharedPostResponse sharedPost,
		PostPermissionsResponse permissions) {

	public PostResponse {
		media = List.copyOf(media);
	}
}
