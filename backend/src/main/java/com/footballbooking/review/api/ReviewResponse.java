package com.footballbooking.review.api;

import java.time.Instant;

import com.footballbooking.review.domain.Review;
import com.footballbooking.review.domain.ReviewStatus;

public record ReviewResponse(
		Long id,
		Long bookingId,
		Long customerId,
		String customerName,
		Long stadiumId,
		int rating,
		String comment,
		ReviewStatus status,
		Instant createdAt,
		Instant updatedAt) {

	public static ReviewResponse from(Review review) {
		return new ReviewResponse(
				review.getId(),
				review.getBooking().getId(),
				review.getCustomer().getId(),
				review.getCustomer().getFullName(),
				review.getStadium().getId(),
				review.getRating(),
				review.getComment(),
				review.getStatus(),
				review.getCreatedAt(),
				review.getUpdatedAt());
	}
}
