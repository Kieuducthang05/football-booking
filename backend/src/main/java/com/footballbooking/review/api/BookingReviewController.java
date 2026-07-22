package com.footballbooking.review.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.review.application.ReviewService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/bookings")
public class BookingReviewController {

	private final ReviewService reviewService;

	public BookingReviewController(ReviewService reviewService) {
		this.reviewService = reviewService;
	}

	@PostMapping("/{id}/review")
	@ResponseStatus(HttpStatus.CREATED)
	public ResponseEntity<ReviewResponse> create(
			@PathVariable Long id,
			@Valid @RequestBody CreateReviewRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(reviewService.create(id, request));
	}
}
