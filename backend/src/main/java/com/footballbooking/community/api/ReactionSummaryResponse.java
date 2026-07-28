package com.footballbooking.community.api;

import java.util.EnumMap;
import java.util.Map;

import com.footballbooking.community.domain.PostReactionType;

public final class ReactionSummaryResponse {

	private final long total;
	private final Map<PostReactionType, Long> counts;

	public ReactionSummaryResponse(Map<PostReactionType, Long> counts) {
		EnumMap<PostReactionType, Long> normalized = new EnumMap<>(PostReactionType.class);
		for (PostReactionType type : PostReactionType.values()) {
			normalized.put(type, counts.getOrDefault(type, 0L));
		}
		this.counts = Map.copyOf(normalized);
		this.total = normalized.values().stream().mapToLong(Long::longValue).sum();
	}

	public long getTotal() {
		return total;
	}

	public long getLIKE() {
		return counts.get(PostReactionType.LIKE);
	}

	public long getLOVE() {
		return counts.get(PostReactionType.LOVE);
	}

	public long getHAHA() {
		return counts.get(PostReactionType.HAHA);
	}

	public long getWOW() {
		return counts.get(PostReactionType.WOW);
	}

	public long getSAD() {
		return counts.get(PostReactionType.SAD);
	}

	public long getANGRY() {
		return counts.get(PostReactionType.ANGRY);
	}
}
