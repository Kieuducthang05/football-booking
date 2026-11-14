package com.footballbooking.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

class ContextPathRateLimitTests {
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-14T00:00:30Z"), ZoneOffset.UTC);
	private static final AuthRateLimitProperties.Limit LIMIT = new AuthRateLimitProperties.Limit(1, Duration.ofMinutes(1));
	static Stream<Arguments> paths() {
		return Stream.of("", "/booking").flatMap(context -> Stream.of("login", "register", "google",
				"forgot-password", "reset-password", "refresh-token", "logout")
				.map(endpoint -> Arguments.of(context, "/api/auth/" + endpoint)));
	}
	private AuthRateLimitFilter auth(SecurityErrorWriter writer) {
		return new AuthRateLimitFilter(new AuthRateLimitProperties(true, 100,
				LIMIT, LIMIT, LIMIT, LIMIT, LIMIT, LIMIT), writer, CLOCK);
	}
	private LoginRateLimitFilter login(SecurityErrorWriter writer) {
		return new LoginRateLimitFilter(new LoginRateLimitProperties(true, 1, Duration.ofMinutes(1)), writer, CLOCK);
	}
	private MockHttpServletRequest request(String context, String path) {
		var request = new MockHttpServletRequest("POST", context + path);
		request.setContextPath(context);
		request.setRemoteAddr("203.0.113.7");
		return request;
	}

	@ParameterizedTest @MethodSource("paths")
	void quotaAppliesAtRootAndUnderContextPath(String context, String path) throws Exception {
		var writer = mock(SecurityErrorWriter.class);
		OncePerRequestFilter filter = path.endsWith("/login") ? login(writer) : auth(writer);
		var accepted = new MockFilterChain();
		filter.doFilter(request(context, path), new MockHttpServletResponse(), accepted);
		assertThat(accepted.getRequest()).isNotNull();
		verifyNoInteractions(writer);
		var denied = new MockFilterChain();
		var response = new MockHttpServletResponse();
		filter.doFilter(request(context, path), response, denied);
		assertThat(denied.getRequest()).isNull();
		assertThat(response.getHeader("Retry-After")).isEqualTo("30");
		verify(writer).write(any(), eq(response), eq(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS), anyString(), anyString());
	}

	@Test void unrelatedPathsAndGetRequestsAreNotTreatedAsLogin() throws Exception {
		var writer = mock(SecurityErrorWriter.class);
		for (OncePerRequestFilter filter : new OncePerRequestFilter[]{login(writer), auth(writer)}) {
			for (String path : new String[]{"/other/api/auth/login", "/api/auth/login-extra"}) {
				var chain = new MockFilterChain();
				filter.doFilter(request("/booking", path), new MockHttpServletResponse(), chain);
				assertThat(chain.getRequest()).isNotNull();
			}
			var get = request("/booking", "/api/auth/login");
			get.setMethod("GET");
			filter.doFilter(get, new MockHttpServletResponse(), new MockFilterChain());
		}
		verifyNoInteractions(writer);
	}
}
