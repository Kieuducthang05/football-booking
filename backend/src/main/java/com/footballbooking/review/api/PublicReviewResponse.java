package com.footballbooking.review.api;

import java.time.Instant;

import com.footballbooking.review.domain.Review;
import com.footballbooking.review.domain.ReviewStatus;

/** Public projection: never expose booking or customer identifiers. */
public record PublicReviewResponse(
		Long id,
		String customerName,
		Long stadiumId,
		int rating,
		String comment,
		ReviewStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static PublicReviewResponse from(Review review) {
		return new PublicReviewResponse(
				review.getId(), review.getCustomer().getFullName(), review.getStadium().getId(),
				review.getRating(), review.getComment(), review.getStatus(),
				review.getCreatedAt(), review.getUpdatedAt());
	}
}
