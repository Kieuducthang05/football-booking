package com.footballbooking.community.api;

import java.util.List;

import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreatePostRequest(
		@Size(max = 5000) String body,
		@Size(max = 10) List<@Positive Long> mediaFileIds) {

	public CreatePostRequest {
		mediaFileIds = mediaFileIds == null ? List.of() : List.copyOf(mediaFileIds);
	}
}
