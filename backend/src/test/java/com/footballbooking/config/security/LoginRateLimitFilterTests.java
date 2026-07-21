package com.footballbooking.config.security;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LoginRateLimitFilterTests {

	@Test
	void rejectsRequestsOverTheConfiguredPerClientWindow() throws Exception {
		SecurityErrorWriter errorWriter = mock(SecurityErrorWriter.class);
		LoginRateLimitFilter filter = new LoginRateLimitFilter(
				new LoginRateLimitProperties(true, 1, Duration.ofMinutes(1)),
				errorWriter,
				Clock.fixed(Instant.parse("2026-07-21T00:00:30Z"), ZoneOffset.UTC));
		MockFilterChain acceptedChain = new MockFilterChain();
		MockHttpServletRequest accepted = loginRequest("203.0.113.10");

		filter.doFilter(accepted, new MockHttpServletResponse(), acceptedChain);

		verifyNoInteractions(errorWriter);
		MockHttpServletRequest rejected = loginRequest("203.0.113.10");
		MockHttpServletResponse rejectedResponse = new MockHttpServletResponse();
		filter.doFilter(rejected, rejectedResponse, new MockFilterChain());

		verify(errorWriter, times(1)).write(
				rejected,
				rejectedResponse,
				HttpStatus.TOO_MANY_REQUESTS,
				"LOGIN_RATE_LIMITED",
				"Too many login requests; retry later");
	}

	private MockHttpServletRequest loginRequest(String remoteAddress) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
		request.setRemoteAddr(remoteAddress);
		return request;
	}
}
