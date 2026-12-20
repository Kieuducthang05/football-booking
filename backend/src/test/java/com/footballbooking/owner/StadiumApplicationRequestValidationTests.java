package com.footballbooking.owner;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import com.footballbooking.common.exception.GlobalExceptionHandler;
import com.footballbooking.owner.api.StadiumApplicationController;
import com.footballbooking.owner.application.StadiumApplicationService;

class StadiumApplicationRequestValidationTests {
	private final StadiumApplicationService service = mock(StadiumApplicationService.class);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new StadiumApplicationController(service))
			.setControllerAdvice(new GlobalExceptionHandler()).build();

	private String body(String route, int length) {
		String prefix = "https://example.test/";
		String url = prefix + "x".repeat(length - prefix.length());
		String evidence = route.equals("nested")
				? "\"verificationDocuments\":[],\"evidences\":[{\"sourceType\":\"LINK\",\"category\":\"OTHER\",\"externalUrl\":\"" + url + "\"}]"
				: "\"verificationDocuments\":[\"" + url + "\"]";
		return "{\"businessName\":\"Football Center\",\"contactPhone\":\"0901234567\"," + evidence + "}";
	}

	@ParameterizedTest
	@ValueSource(strings = {"nested", "legacy"})
	void oversizedEvidenceUrlsAreRejectedBeforeService(String route) throws Exception {
		mvc.perform(post("/api/stadium-applications").contentType(MediaType.APPLICATION_JSON).content(body(route, 2049)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		verifyNoInteractions(service);
	}

	@ParameterizedTest
	@ValueSource(strings = {"nested", "legacy"})
	void maximumLengthEvidenceUrlsStillReachService(String route) throws Exception {
		mvc.perform(post("/api/stadium-applications").contentType(MediaType.APPLICATION_JSON).content(body(route, 2048)))
				.andExpect(status().isCreated());
		verify(service).create(argThat(request -> route.equals("nested")
				? request.evidences().getFirst().externalUrl().length() == 2048
				: request.verificationDocuments().getFirst().length() == 2048));
	}

	@Test
	void fileEvidenceDoesNotRequireAnExternalUrl() throws Exception {
		mvc.perform(post("/api/stadium-applications").contentType(MediaType.APPLICATION_JSON).content("""
				{"businessName":"Football Center","contactPhone":"0901234567",
				 "verificationDocuments":[],"evidences":[{"sourceType":"FILE","category":"OTHER","fileId":42}]}
				"""))
				.andExpect(status().isCreated());
		verify(service).create(argThat(request -> request.evidences().getFirst().externalUrl() == null));
	}
}
