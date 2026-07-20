package com.footballbooking.common.exception;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTests {

	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new FailingController())
				.setControllerAdvice(new GlobalExceptionHandler())
				.build();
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

		@GetMapping("/test/not-found")
		void notFound() {
			throw new ResourceNotFoundException("Stadium was not found");
		}

		@GetMapping("/test/unexpected")
		void unexpected() {
			throw new IllegalStateException("Sensitive detail");
		}
	}
}
