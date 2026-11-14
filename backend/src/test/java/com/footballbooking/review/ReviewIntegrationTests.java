package com.footballbooking.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.footballbooking.PostgresIntegrationTest;
import com.footballbooking.auth.application.TokenService;
import com.footballbooking.auth.infrastructure.RefreshTokenRepository;
import com.footballbooking.booking.domain.Booking;
import com.footballbooking.booking.domain.BookingStatus;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.booking.infrastructure.BookingStatusHistoryRepository;
import com.footballbooking.field.domain.Field;
import com.footballbooking.field.domain.FieldType;
import com.footballbooking.field.infrastructure.FieldRepository;
import com.footballbooking.review.domain.ReviewStatus;
import com.footballbooking.review.infrastructure.ReviewRepository;
import com.footballbooking.stadium.domain.Stadium;
import com.footballbooking.stadium.domain.StadiumStatus;
import com.footballbooking.stadium.infrastructure.StadiumRepository;
import com.footballbooking.user.domain.User;
import com.footballbooking.user.infrastructure.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class ReviewIntegrationTests extends PostgresIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private ReviewRepository reviewRepository;

	@Autowired
	private BookingRepository bookingRepository;

	@Autowired
	private BookingStatusHistoryRepository statusHistoryRepository;

	@Autowired
	private FieldRepository fieldRepository;

	@Autowired
	private StadiumRepository stadiumRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private TokenService tokenService;

	private int bookingSequence;

	@BeforeEach
	void setUp() {
		cleanDatabase();
		bookingSequence = 0;
	}

	@AfterEach
	void tearDown() {
		cleanDatabase();
	}

	@Test
	void onlyBookingCustomerCanReviewAndBookingMustBeCompleted() throws Exception {
		Fixture fixture = createFixture();
		Booking pending = createBooking(fixture.customer(), fixture.field(), BookingStatus.CONFIRMED);
		Booking completed = createBooking(fixture.customer(), fixture.field(), BookingStatus.COMPLETED);
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String otherCustomerToken = tokenService.createAccessToken(fixture.otherCustomer());

		mockMvc.perform(post("/api/bookings/{id}/review", pending.getId())
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":5,\"comment\":\"Good field\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("BOOKING_NOT_COMPLETED"));

		mockMvc.perform(post("/api/bookings/{id}/review", completed.getId())
				.header("Authorization", bearer(otherCustomerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":5}"))
				.andExpect(status().isNotFound());

		mockMvc.perform(post("/api/bookings/{id}/review", completed.getId())
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.validationErrors.rating").exists());

		assertThat(reviewRepository.count()).isZero();
	}

	@Test
	void eachBookingHasOneReviewAndOnlyItsAuthorCanEditOrDeleteIt() throws Exception {
		Fixture fixture = createFixture();
		Booking completed = createBooking(fixture.customer(), fixture.field(), BookingStatus.COMPLETED);
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String otherCustomerToken = tokenService.createAccessToken(fixture.otherCustomer());
		JsonNode review = createReview(customerToken, completed.getId(), 5, "  Very   good  ");
		long reviewId = review.get("id").asLong();

		assertThat(review.get("comment").asText()).isEqualTo("Very good");
		createReviewExpecting(customerToken, completed.getId(), 4, "Again", 409);

		mockMvc.perform(put("/api/reviews/{id}", reviewId)
				.header("Authorization", bearer(otherCustomerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":1,\"comment\":\"Not mine\"}"))
				.andExpect(status().isNotFound());

		mockMvc.perform(put("/api/reviews/{id}", reviewId)
				.header("Authorization", bearer(customerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":4,\"comment\":\" Updated \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.rating").value(4))
				.andExpect(jsonPath("$.comment").value("Updated"));

		mockMvc.perform(delete("/api/reviews/{id}", reviewId)
				.header("Authorization", bearer(otherCustomerToken)))
				.andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/reviews/{id}", reviewId)
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isNoContent());

		assertThat(reviewRepository.findById(reviewId).orElseThrow().getStatus())
				.isEqualTo(ReviewStatus.DELETED);
		createReviewExpecting(customerToken, completed.getId(), 5, "Recreate", 409);
	}

	@Test
	void publicReviewsArePagedAndStadiumRatingReflectsCreateUpdateAndDelete() throws Exception {
		Fixture fixture = createFixture();
		Booking firstBooking = createBooking(fixture.customer(), fixture.field(), BookingStatus.COMPLETED);
		Booking secondBooking = createBooking(
				fixture.otherCustomer(), fixture.field(), BookingStatus.COMPLETED);
		String customerToken = tokenService.createAccessToken(fixture.customer());
		String otherCustomerToken = tokenService.createAccessToken(fixture.otherCustomer());
		JsonNode firstReview = createReview(customerToken, firstBooking.getId(), 5, "Excellent");
		JsonNode secondReview = createReview(otherCustomerToken, secondBooking.getId(), 3, "Fine");

		mockMvc.perform(get("/api/stadiums/{id}/reviews", fixture.stadium().getId())
				.param("page", "0")
				.param("size", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].bookingId").doesNotHaveJsonPath())
				.andExpect(jsonPath("$.content[0].customerId").doesNotHaveJsonPath())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.totalPages").value(2));

		mockMvc.perform(get("/api/stadiums/{id}", fixture.stadium().getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.averageRating").value(4.00))
				.andExpect(jsonPath("$.reviewCount").value(2));

		mockMvc.perform(put("/api/reviews/{id}", secondReview.get("id").asLong())
				.header("Authorization", bearer(otherCustomerToken))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":1,\"comment\":\"Changed\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(get("/api/stadiums/{id}", fixture.stadium().getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.averageRating").value(3.00))
				.andExpect(jsonPath("$.reviewCount").value(2));

		mockMvc.perform(delete("/api/reviews/{id}", firstReview.get("id").asLong())
				.header("Authorization", bearer(customerToken)))
				.andExpect(status().isNoContent());
		mockMvc.perform(get("/api/stadiums/{id}", fixture.stadium().getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.averageRating").value(1.00))
				.andExpect(jsonPath("$.reviewCount").value(1));
		mockMvc.perform(get("/api/stadiums/{id}/reviews", fixture.stadium().getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	private JsonNode createReview(
			String token,
			Long bookingId,
			int rating,
			String comment) throws Exception {
		String response = mockMvc.perform(post("/api/bookings/{id}/review", bookingId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":%d,\"comment\":%s}".formatted(
						rating, objectMapper.writeValueAsString(comment))))
				.andExpect(status().isCreated())
				.andReturn()
				.getResponse()
				.getContentAsString();
		return objectMapper.readTree(response);
	}

	private void createReviewExpecting(
			String token,
			Long bookingId,
			int rating,
			String comment,
			int expectedStatus) throws Exception {
		mockMvc.perform(post("/api/bookings/{id}/review", bookingId)
				.header("Authorization", bearer(token))
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"rating\":%d,\"comment\":%s}".formatted(
						rating, objectMapper.writeValueAsString(comment))))
				.andExpect(status().is(expectedStatus))
				.andExpect(jsonPath("$.code").value("REVIEW_ALREADY_EXISTS"));
	}

	private void cleanDatabase() {
		reviewRepository.deleteAllInBatch();
		statusHistoryRepository.deleteAllInBatch();
		bookingRepository.deleteAllInBatch();
		fieldRepository.deleteAllInBatch();
		stadiumRepository.deleteAllInBatch();
		refreshTokenRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private Fixture createFixture() {
		String suffix = Long.toUnsignedString(System.nanoTime());
		User owner = createUser("owner-" + suffix + "@example.com", "Owner");
		User customer = createUser("customer-" + suffix + "@example.com", "Customer");
		User otherCustomer = createUser("other-" + suffix + "@example.com", "Other Customer");
		Stadium stadium = stadiumRepository.saveAndFlush(Stadium.create(
				owner,
				"Review Stadium",
				null,
				"123 Nguyen Hue",
				"Ben Nghe",
				"District 1",
				"Ho Chi Minh City",
				"+84901234567",
				StadiumStatus.ACTIVE));
		Field field = fieldRepository.saveAndFlush(Field.create(
				stadium,
				"Review Field",
				FieldType.FIVE_A_SIDE,
				"Natural grass",
				null));
		return new Fixture(customer, otherCustomer, stadium, field);
	}

	private User createUser(String email, String fullName) {
		return userRepository.saveAndFlush(User.createCustomer(
				email,
				null,
				passwordEncoder.encode("StrongPass123"),
				fullName));
	}

	private Booking createBooking(User customer, Field field, BookingStatus status) {
		Booking booking = Booking.createLegacySnapshot(
				"BK-R12-%04d".formatted(++bookingSequence),
				customer,
				field,
				LocalDate.now(ZoneOffset.UTC).minusDays(1),
				LocalTime.of(8, 0),
				LocalTime.of(9, 0),
				new BigDecimal("100000.00"),
				new BigDecimal("100000.00"),
				Instant.now(),
				customer.getFullName(),
				"+84901234567",
				null);
		booking.applyGuardedTransition(status, Instant.now());
		return bookingRepository.saveAndFlush(booking);
	}

	private String bearer(String token) {
		return "Bearer " + token;
	}

	private record Fixture(User customer, User otherCustomer, Stadium stadium, Field field) {
	}
}
