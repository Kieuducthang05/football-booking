package com.footballbooking.community.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModerateCommunityContentRequest(
		@NotBlank
		@Size(max = 1000)
		String reason) {
}
