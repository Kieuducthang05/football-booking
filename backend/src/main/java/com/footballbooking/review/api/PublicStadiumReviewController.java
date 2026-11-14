package com.footballbooking.review.api;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.footballbooking.common.api.PageResponse;
import com.footballbooking.review.application.ReviewService;

@RestController
@RequestMapping("/api/stadiums")
public class PublicStadiumReviewController {

	private final ReviewService reviewService;

	public PublicStadiumReviewController(ReviewService reviewService) {
		this.reviewService = reviewService;
	}

	@GetMapping("/{id}/reviews")
	public PageResponse<PublicReviewResponse> list(
			@PathVariable Long id,
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size) {
		return reviewService.listPublic(id, page, size);
	}
}
