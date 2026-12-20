package com.footballbooking.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.footballbooking.auth.api.AuthController;
import com.footballbooking.auth.api.ForgotPasswordRequest;
import com.footballbooking.auth.application.*;
import com.footballbooking.common.exception.BusinessException;
import com.footballbooking.common.exception.GlobalExceptionHandler;

class ForgotPasswordPrivacyTests {
	private final PasswordResetService resets = mock(PasswordResetService.class);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AuthController(
			mock(AuthService.class), mock(GoogleAuthService.class), resets))
			.setControllerAdvice(new GlobalExceptionHandler()).build();

	@Test
	void mailFailureReturnsTheSameResponseAsAnUnknownAccount() throws Exception {
		String generic = "If an active account exists for this email, a reset code has been sent";
		when(resets.requestCode(new ForgotPasswordRequest("missing@example.test"))).thenReturn(generic);
		when(resets.requestCode(new ForgotPasswordRequest("private@example.test")))
				.thenThrow(new BusinessException("EMAIL_DELIVERY_UNAVAILABLE", "private SMTP details", HttpStatus.SERVICE_UNAVAILABLE));
		String unknown = mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"missing@example.test\"}"))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		String failed = mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"private@example.test\"}"))
				.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
		assertThat(failed).isEqualTo(unknown).doesNotContain("private", "SMTP");
	}

	@Test
	void unrelatedBusinessFailureIsNotHidden() throws Exception {
		when(resets.requestCode(any())).thenThrow(new BusinessException("OTHER_FAILURE", "Unavailable", HttpStatus.SERVICE_UNAVAILABLE));
		mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"private@example.test\"}"))
				.andExpect(status().isServiceUnavailable());
	}

	@Test
	void invalidEmailIsRejectedBeforeService() throws Exception {
		mvc.perform(post("/api/auth/forgot-password").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"invalid\"}"))
				.andExpect(status().isBadRequest());
		verifyNoInteractions(resets);
	}
}
