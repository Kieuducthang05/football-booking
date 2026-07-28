package com.footballbooking.community.api;

import com.footballbooking.community.domain.PostReactionType;

public record ReactionResponse(
		PostReactionType myReaction,
		ReactionSummaryResponse summary) {
}
