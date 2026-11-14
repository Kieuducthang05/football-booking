package com.footballbooking.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.config.security.CurrentUserProvider;
import com.footballbooking.review.api.PublicStadiumReviewController;
import com.footballbooking.review.api.ReviewResponse;
import com.footballbooking.review.application.ReviewService;
import com.footballbooking.review.domain.Review;
import com.footballbooking.review.domain.ReviewStatus;
import com.footballbooking.review.infrastructure.ReviewRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import tools.jackson.databind.ObjectMapper;

class PublicReviewResponseTests {
	@Test
	void publicControllerSerializesOnlyPublicFieldsWithoutReadingBooking() {
		ReviewRepository reviews = mock(ReviewRepository.class);
		StadiumRepository stadiums = mock(StadiumRepository.class);
		Stadium stadium = mock(Stadium.class);
		User customer = mock(User.class);
		Review review = mock(Review.class);
		when(stadiums.findByIdAndStatus(9L, StadiumStatus.ACTIVE)).thenReturn(Optional.of(stadium));
		when(review.getId()).thenReturn(3L);
		when(review.getCustomer()).thenReturn(customer);
		when(customer.getFullName()).thenReturn("Reviewer");
		when(review.getStadium()).thenReturn(stadium);
		when(stadium.getId()).thenReturn(9L);
		when(review.getRating()).thenReturn(5);
		when(review.getComment()).thenReturn("Good field");
		when(review.getStatus()).thenReturn(ReviewStatus.PUBLISHED);
		when(reviews.findPublicByStadiumId(eq(9L), eq(ReviewStatus.PUBLISHED), any()))
				.thenReturn(new PageImpl<>(List.of(review)));
		ReviewService service = new ReviewService(reviews, mock(BookingRepository.class), stadiums,
				mock(CurrentUserProvider.class));
		var response = new PublicStadiumReviewController(service).list(9L, 0, 20);
		var json = new ObjectMapper().valueToTree(response);
		var item = json.get("content").get(0);
		assertThat(item.has("bookingId")).isFalse();
		assertThat(item.has("customerId")).isFalse();
		assertThat(item.get("customerName").asText()).isEqualTo("Reviewer");
		assertThat(item.get("rating").asInt()).isEqualTo(5);
		assertThat(item.get("comment").asText()).isEqualTo("Good field");
		assertThat(json.get("totalElements").asLong()).isEqualTo(1);
		verify(review, never()).getBooking();
		verify(customer, never()).getId();
	}

	@Test
	void privateResponseRetainsIdentifiersForExistingMutationContract() {
		Review review = mock(Review.class);
		Booking booking = mock(Booking.class);
		User customer = mock(User.class);
		Stadium stadium = mock(Stadium.class);
		when(review.getBooking()).thenReturn(booking);
		when(booking.getId()).thenReturn(42L);
		when(review.getCustomer()).thenReturn(customer);
		when(customer.getId()).thenReturn(7L);
		when(review.getStadium()).thenReturn(stadium);
		var json = new ObjectMapper().valueToTree(ReviewResponse.from(review));
		assertThat(json.get("bookingId").asLong()).isEqualTo(42);
		assertThat(json.get("customerId").asLong()).isEqualTo(7);
	}
}
