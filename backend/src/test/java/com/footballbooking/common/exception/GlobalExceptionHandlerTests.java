package com.footballbooking.common.exception;

import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTests {

	private MockMvc mockMvc;
	private FailingController controller;

	@BeforeEach
	void setUp() {
		controller = new FailingController();
		mockMvc = MockMvcBuilders.standaloneSetup(controller)
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
	}

	@Test
	void namedOccupancyConstraintUsesStableConflictContract() throws Exception {
		controller.dataIntegrityException = postgresViolation(
				"23P01", "ex_field_slot_occupancies_active_range");

		mockMvc.perform(get("/test/data-integrity"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"))
				.andExpect(jsonPath("$.message")
						.value("The requested field slot is no longer available"));
	}

	@Test
	void namedActiveSlotUniqueIndexUsesStableConflictContract() throws Exception {
		controller.dataIntegrityException = postgresViolation(
				"23505", "ux_field_slot_occupancies_active_slot");

		mockMvc.perform(get("/test/data-integrity"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"))
				.andExpect(jsonPath("$.message")
						.value("The requested field slot is no longer available"));
	}

	@Test
	void transitionalLegacyBookingSlotIndexUsesStableConflictContract() throws Exception {
		controller.dataIntegrityException = postgresViolation(
				"23505", "ux_bookings_active_fixed_slot");

		mockMvc.perform(get("/test/data-integrity"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("SLOT_OCCUPANCY_CONFLICT"));
	}

	@Test
	void unrelatedDataIntegrityViolationIsNotMisclassifiedAsSlotConflict() throws Exception {
		controller.dataIntegrityException = postgresViolation("23505", "uk_users_email");

		mockMvc.perform(get("/test/data-integrity"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
	}

	private DataIntegrityViolationException postgresViolation(
			String sqlState,
			String constraintName) {
		PSQLException postgres = mock(PSQLException.class);
		ServerErrorMessage serverError = mock(ServerErrorMessage.class);
		when(postgres.getSQLState()).thenReturn(sqlState);
		when(postgres.getServerErrorMessage()).thenReturn(serverError);
		when(serverError.getConstraint()).thenReturn(constraintName);
		return new DataIntegrityViolationException("constraint violation", postgres);
	}

	@Test
	void notFoundUsesTheStandardErrorResponse() throws Exception {
		mockMvc.perform(get("/test/not-found"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
				.andExpect(jsonPath("$.message").value("Stadium was not found"))
				.andExpect(jsonPath("$.path").value("/test/not-found"))
				.andExpect(jsonPath("$.trace").doesNotExist());
	}

	@Test
	void unexpectedErrorsDoNotExposeTheirDetails() throws Exception {
		mockMvc.perform(get("/test/unexpected"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
				.andExpect(jsonPath("$.message").value("An unexpected error occurred"))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not("Sensitive detail")))
				.andExpect(jsonPath("$.trace").doesNotExist());
	}

	@RestController
	private static class FailingController {

		private RuntimeException dataIntegrityException;

		@GetMapping("/test/not-found")
		void notFound() {
			throw new ResourceNotFoundException("Stadium was not found");
		}

		@GetMapping("/test/unexpected")
		void unexpected() {
			throw new IllegalStateException("Sensitive detail");
		}

		@GetMapping("/test/data-integrity")
		void dataIntegrity() {
			throw dataIntegrityException;
		}
	}
}
