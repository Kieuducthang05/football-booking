package com.footballbooking.review.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record UpdateReviewRequest(
		@Min(value = 1, message = "rating must be between 1 and 5")
		@Max(value = 5, message = "rating must be between 1 and 5")
		int rating,
		@Size(max = 2000, message = "comment must not exceed 2000 characters")
		String comment) {
}
