package com.footballbooking.community.api;

import java.time.Instant;
import java.util.List;

import com.footballbooking.community.domain.CommunityContentStatus;

/** Unavailable originals retain only their reference ID; other metadata is redacted. */
public record SharedPostResponse(
		Long id,
		CommunityAuthorResponse author,
		String body,
		List<CommunityMediaResponse> media,
		CommunityContentStatus status,
		Instant createdAt,
		boolean available) {

	public SharedPostResponse {
		media = List.copyOf(media);
	}
}
