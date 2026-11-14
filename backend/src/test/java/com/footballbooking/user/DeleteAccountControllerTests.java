package com.footballbooking.user;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.footballbooking.user.api.DeleteAccountRequest;
import com.footballbooking.user.api.UserProfileController;
import com.footballbooking.user.application.UserProfileService;

class DeleteAccountControllerTests {
	final UserProfileService service = mock(UserProfileService.class);
	final MockMvc mvc = MockMvcBuilders.standaloneSetup(new UserProfileController(service))
			.setControllerAdvice(new com.footballbooking.common.exception.GlobalExceptionHandler()).build();
	@Test void bodyIsRequired() throws Exception {
		mvc.perform(delete("/api/users/me")).andExpect(status().isBadRequest());
		verifyNoInteractions(service);
	}
	@Test void oversizedProofIsRejectedBeforeService() throws Exception {
		var result = mvc.perform(delete("/api/users/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"googleCredential\":\"" + "x".repeat(8193) + "\"}"))
				.andExpect(status().isBadRequest()).andReturn();
		org.assertj.core.api.Assertions.assertThat(result.getResponse().getContentAsString())
				.doesNotContain("x".repeat(8193));
		verifyNoInteractions(service);
	}
	@Test void passwordProofIsPassedToService() throws Exception {
		mvc.perform(delete("/api/users/me").contentType(MediaType.APPLICATION_JSON)
				.content("{\"currentPassword\":\"password\"}"))
				.andExpect(status().isNoContent());
		verify(service).deleteAccount(new DeleteAccountRequest("password", null));
	}
}
