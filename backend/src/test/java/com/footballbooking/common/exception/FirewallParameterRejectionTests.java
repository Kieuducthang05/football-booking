package com.footballbooking.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.springframework.security.web.firewall.StrictHttpFirewall;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

class FirewallParameterRejectionTests {

	private final ParameterController controller = new ParameterController();
	private final StrictHttpFirewall firewall = new StrictHttpFirewall();
	private final Filter filter = (request, response, chain) ->
			chain.doFilter(firewall.getFirewalledRequest((HttpServletRequest) request), response);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
			.setControllerAdvice(new GlobalExceptionHandler()).addFilters(filter).build();

	@Test
	void rejectedParameterNameReturnsGenericBadRequestWithoutInvokingController() throws Exception {
		String response = mvc.perform(get("/test/firewall-parameters").param("private\u0000name", "value"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST_PARAMETER"))
				.andExpect(jsonPath("$.trace").doesNotExist())
				.andReturn().getResponse().getContentAsString();
		assertThat(response).doesNotContain("private", "RequestRejectedException");
		assertThat(controller.calls).hasValue(0);
	}

	@Test
	void rejectedParameterValueReturnsGenericBadRequestWithoutInvokingController() throws Exception {
		// Values are configurable separately from the default parameter-name policy.
		firewall.setAllowedParameterValues(value -> value.indexOf('\u0000') < 0);
		String response = mvc.perform(get("/test/firewall-parameters").param("value", "private\u0000value"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_REQUEST_PARAMETER"))
				.andReturn().getResponse().getContentAsString();
		assertThat(response).doesNotContain("private", "RequestRejectedException");
		assertThat(controller.calls).hasValue(0);
	}

	@Test
	void acceptedParametersStillReachController() throws Exception {
		mvc.perform(get("/test/firewall-parameters").param("value", "valid"))
				.andExpect(status().isOk());
		assertThat(controller.calls).hasValue(1);
	}

	@RestController
	static class ParameterController {
		final AtomicInteger calls = new AtomicInteger();
		@GetMapping("/test/firewall-parameters")
		public int inspect(@RequestParam Map<String, String> parameters) {
			return calls.incrementAndGet();
		}
	}
}
