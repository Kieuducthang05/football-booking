package com.footballbooking.community.api;

public record CommunityMediaResponse(
		Long id,
		String originalFileName,
		String contentType,
		long size,
		String contentUrl,
		int position) {
}
