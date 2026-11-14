package com.footballbooking.review.application;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.api.PageResponse;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.ResourceNotFoundException;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.review.api.CreateReviewRequest;
import com.footballbooking.review.api.ReviewResponse;
import com.footballbooking.review.api.PublicReviewResponse;
import com.footballbooking.review.api.UpdateReviewRequest;
import com.footballbooking.review.domain.Review;
import com.footballbooking.review.domain.ReviewStatus;
import com.footballbooking.review.infrastructure.ReviewRepository;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;

@Service
public class ReviewService {

	private final ReviewRepository reviewRepository;
	private final BookingRepository bookingRepository;
	private final StadiumRepository stadiumRepository;
	private final CurrentUserProvider currentUserProvider;

	public ReviewService(
			ReviewRepository reviewRepository,
			BookingRepository bookingRepository,
			StadiumRepository stadiumRepository,
			CurrentUserProvider currentUserProvider) {
		this.reviewRepository = reviewRepository;
		this.bookingRepository = bookingRepository;
		this.stadiumRepository = stadiumRepository;
		this.currentUserProvider = currentUserProvider;
	}

	@Transactional
	public ReviewResponse create(Long bookingId, CreateReviewRequest request) {
		Long customerId = currentUserProvider.requireUserId();
		Booking booking = bookingRepository.findOwnedByIdForUpdate(bookingId, customerId)
				.orElseThrow(() -> new ResourceNotFoundException("Booking not found"));
		if (booking.getStatus() != BookingStatus.COMPLETED) {
			throw new BusinessException(
					"BOOKING_NOT_COMPLETED",
					"Only completed bookings can be reviewed",
					HttpStatus.CONFLICT);
		}
		if (reviewRepository.existsByBookingId(bookingId)) {
			throw duplicateReview();
		}

		Review review = Review.create(
				booking,
				booking.getCustomer(),
				booking.getField().getStadium(),
				request.rating(),
				normalizeComment(request.comment()));
		try {
			return ReviewResponse.from(reviewRepository.saveAndFlush(review));
		}
		catch (DataIntegrityViolationException exception) {
			throw duplicateReview();
		}
	}

	@Transactional
	public ReviewResponse update(Long reviewId, UpdateReviewRequest request) {
		Review review = requireOwnedReview(reviewId);
		review.update(request.rating(), normalizeComment(request.comment()));
		return ReviewResponse.from(reviewRepository.saveAndFlush(review));
	}

	@Transactional
	public void delete(Long reviewId) {
		Review review = requireOwnedReview(reviewId);
		review.delete();
		reviewRepository.saveAndFlush(review);
	}

	@Transactional(readOnly = true)
	public PageResponse<PublicReviewResponse> listPublic(Long stadiumId, int page, int size) {
		validatePage(page, size);
		stadiumRepository.findByIdAndStatus(stadiumId, StadiumStatus.ACTIVE)
				.orElseThrow(() -> new ResourceNotFoundException("Stadium not found"));
		Page<Review> result = reviewRepository.findPublicByStadiumId(
				stadiumId,
				ReviewStatus.PUBLISHED,
				PageRequest.of(page, size, Sort.by(
						Sort.Order.desc("createdAt"),
						Sort.Order.desc("id"))));
		return PageResponse.of(
				result.getContent().stream().map(PublicReviewResponse::from).toList(),
				page,
				size,
				result.getTotalElements());
	}

	@Transactional(readOnly = true)
	public RatingSummary getPublicRatingSummary(Long stadiumId) {
		Double average = reviewRepository.findAverageRating(stadiumId, ReviewStatus.PUBLISHED);
		long count = reviewRepository.countByStadiumIdAndStatus(stadiumId, ReviewStatus.PUBLISHED);
		return new RatingSummary(
				average == null ? null : BigDecimal.valueOf(average).setScale(2, RoundingMode.HALF_UP),
				count);
	}

	private Review requireOwnedReview(Long reviewId) {
		return reviewRepository.findOwnedById(reviewId, currentUserProvider.requireUserId())
				.orElseThrow(() -> new ResourceNotFoundException("Review not found"));
	}

	private void validatePage(int page, int size) {
		if (page < 0) {
			throw validationError("page must be greater than or equal to zero");
		}
		if (size < 1 || size > 100) {
			throw validationError("size must be between 1 and 100");
		}
		if (page > Integer.MAX_VALUE / size) {
			throw validationError("page is too large");
		}
	}

	private String normalizeComment(String comment) {
		if (comment == null || comment.isBlank()) {
			return null;
		}
		return comment.trim().replaceAll("\\s+", " ");
	}

	private BusinessException duplicateReview() {
		return new BusinessException(
				"REVIEW_ALREADY_EXISTS",
				"This booking has already been reviewed",
				HttpStatus.CONFLICT);
	}

	private BusinessException validationError(String message) {
		return new BusinessException("VALIDATION_ERROR", message, HttpStatus.BAD_REQUEST);
	}

	public record RatingSummary(BigDecimal averageRating, long reviewCount) {
	}
}
