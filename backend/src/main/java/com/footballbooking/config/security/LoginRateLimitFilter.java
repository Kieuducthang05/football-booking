package com.footballbooking.config.security;

import java.io.IOException;
import java.time.Clock;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LoginRateLimitFilter extends OncePerRequestFilter {

	private static final String LOGIN_PATH = "/api/auth/login";
	private static final int MAX_TRACKED_CLIENTS = 10_000;

	private final LoginRateLimitProperties properties;
	private final SecurityErrorWriter errorWriter;
	private final LoginWindowCounter counter;

	public LoginRateLimitFilter(
			LoginRateLimitProperties properties,
			SecurityErrorWriter errorWriter,
			Clock clock) {
		this.properties = properties;
		this.errorWriter = errorWriter;
		this.counter = new LoginWindowCounter(clock, properties.window().toMillis(), MAX_TRACKED_CLIENTS,
				properties.maxRequests());
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !properties.enabled()
				|| !HttpMethod.POST.matches(request.getMethod())
				|| !LOGIN_PATH.equals(SecurityRequestPath.withinApplication(request));
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String remote = request.getRemoteAddr();
		long retryAfterSeconds = counter.retryAfterSeconds(remote == null || remote.isBlank() ? "unknown" : remote);
		if (retryAfterSeconds > 0) {
			response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
			errorWriter.write(
					request,
					response,
					HttpStatus.TOO_MANY_REQUESTS,
					"LOGIN_RATE_LIMITED",
					"Too many login requests; retry later");
			return;
		}

		filterChain.doFilter(request, response);
	}

}
