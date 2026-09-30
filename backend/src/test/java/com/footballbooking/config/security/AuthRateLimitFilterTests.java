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

class AuthRateLimitFilterTests {

	private static final AuthRateLimitProperties.Limit ONE_PER_MINUTE =
			new AuthRateLimitProperties.Limit(1, Duration.ofMinutes(1));

	@Test
	void rejectsRequestsOverTheEndpointSpecificPerClientWindow() throws Exception {
		SecurityErrorWriter errorWriter = mock(SecurityErrorWriter.class);
		AuthRateLimitFilter filter = filter(errorWriter);
		MockHttpServletRequest accepted = request("/api/auth/forgot-password", "203.0.113.10");

		filter.doFilter(accepted, new MockHttpServletResponse(), new MockFilterChain());

		verifyNoInteractions(errorWriter);
		MockHttpServletRequest rejected = request("/api/auth/forgot-password", "203.0.113.10");
		MockHttpServletResponse response = new MockHttpServletResponse();
		filter.doFilter(rejected, response, new MockFilterChain());

		verify(errorWriter, times(1)).write(
				rejected,
				response,
				HttpStatus.TOO_MANY_REQUESTS,
				"AUTH_RATE_LIMITED",
				"Too many authentication requests; retry later");
	}

	@Test
	void keepsSeparateQuotasForDifferentEndpoints() throws Exception {
		SecurityErrorWriter errorWriter = mock(SecurityErrorWriter.class);
		AuthRateLimitFilter filter = filter(errorWriter);

		filter.doFilter(
				request("/api/auth/register", "203.0.113.10"),
				new MockHttpServletResponse(),
				new MockFilterChain());
		filter.doFilter(
				request("/api/auth/google", "203.0.113.10"),
				new MockHttpServletResponse(),
				new MockFilterChain());

		verifyNoInteractions(errorWriter);
	}

	private AuthRateLimitFilter filter(SecurityErrorWriter errorWriter) {
		AuthRateLimitProperties properties = new AuthRateLimitProperties(
				true,
				100,
				ONE_PER_MINUTE,
				ONE_PER_MINUTE,
				ONE_PER_MINUTE,
				ONE_PER_MINUTE,
				ONE_PER_MINUTE,
				ONE_PER_MINUTE);
		return new AuthRateLimitFilter(
				properties,
				errorWriter,
				Clock.fixed(Instant.parse("2026-09-30T00:00:30Z"), ZoneOffset.UTC));
	}

	private MockHttpServletRequest request(String path, String remoteAddress) {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
		request.setRemoteAddr(remoteAddress);
		return request;
	}
}
