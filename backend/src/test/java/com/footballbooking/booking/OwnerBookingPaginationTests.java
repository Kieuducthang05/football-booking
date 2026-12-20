package com.footballbooking.booking;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.support.PageableUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.footballbooking.booking.api.OwnerBookingController;
import com.footballbooking.booking.application.BookingTransitionService;
import com.footballbooking.booking.application.OwnerBookingManagementService;
import com.footballbooking.booking.application.OwnerOfflineBookingService;
import com.footballbooking.booking.infrastructure.BookingRepository;
import com.footballbooking.common.exception.GlobalExceptionHandler;
import com.footballbooking.config.security.CurrentUserProvider;

class OwnerBookingPaginationTests {
	private final BookingRepository repository = mock(BookingRepository.class);
	private final CurrentUserProvider current = mock(CurrentUserProvider.class);
	private final OwnerBookingManagementService service = new OwnerBookingManagementService(
			repository, current, mock(BookingTransitionService.class));
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new OwnerBookingController(
			service, mock(OwnerOfflineBookingService.class)))
			.setControllerAdvice(new GlobalExceptionHandler()).build();

	@BeforeEach
	void setup() {
		when(current.requireUserId()).thenReturn(7L);
		when(repository.searchOwnedBookings(eq(7L), isNull(), isNull(), isNull(), isNull(), any()))
				.thenAnswer(invocation -> {
					Pageable page = invocation.getArgument(5);
					// Apply the same integer-offset check used by Spring Data JPA queries.
					PageableUtils.getOffsetAsInteger(page);
					return Page.empty(page);
				});
	}

	@ParameterizedTest
	@CsvSource({"2147483647,100", "21474837,100", "1073741824,2", "-1,20", "0,0", "0,101"})
	void invalidPaginationReturnsBadRequestBeforeRepository(int page, int size) throws Exception {
		mvc.perform(get("/api/owner/bookings").param("page", Integer.toString(page)).param("size", Integer.toString(size)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		verifyNoInteractions(repository);
	}

	@ParameterizedTest
	@CsvSource({"0,20", "21474836,100", "2147483647,1"})
	void validOffsetBoundariesRemainScopedToCurrentOwner(int page, int size) throws Exception {
		mvc.perform(get("/api/owner/bookings").param("page", Integer.toString(page)).param("size", Integer.toString(size)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.page").value(page))
				.andExpect(jsonPath("$.size").value(size));
		verify(repository).searchOwnedBookings(eq(7L), isNull(), isNull(), isNull(), isNull(), any());
		verifyNoMoreInteractions(repository);
	}
}
