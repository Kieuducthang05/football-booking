package com.footballbooking.config.security;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.footballbooking.common.ratelimit.BoundedWindowCounter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 21)
public class AuthRateLimitFilter extends OncePerRequestFilter {

	private static final Map<String, LimitSelector> PROTECTED_PATHS = Map.of(
			"/api/auth/register", AuthRateLimitProperties::register,
			"/api/auth/google", AuthRateLimitProperties::googleLogin,
			"/api/auth/forgot-password", AuthRateLimitProperties::forgotPassword,
			"/api/auth/reset-password", AuthRateLimitProperties::resetPassword,
			"/api/auth/refresh-token", AuthRateLimitProperties::refreshToken,
			"/api/auth/logout", AuthRateLimitProperties::logout);

	private final AuthRateLimitProperties properties;
	private final SecurityErrorWriter errorWriter;
	private final BoundedWindowCounter<RequestKey> counter;

	public AuthRateLimitFilter(
			AuthRateLimitProperties properties,
			SecurityErrorWriter errorWriter,
			Clock clock) {
		this.properties = properties;
		this.errorWriter = errorWriter;
		this.counter = new BoundedWindowCounter<>(clock, properties.maxTrackedKeys());
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !properties.enabled()
				|| !HttpMethod.POST.matches(request.getMethod())
				|| !PROTECTED_PATHS.containsKey(SecurityRequestPath.withinApplication(request));
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		AuthRateLimitProperties.Limit limit = PROTECTED_PATHS.get(SecurityRequestPath.withinApplication(request))
				.select(properties);
		long retryAfterSeconds = counter.retryAfterSeconds(requestKey(request), limit.maxRequests(), limit.window().toMillis());
		if (retryAfterSeconds > 0) {
			writeRateLimited(request, response, retryAfterSeconds);
			return;
		}
		filterChain.doFilter(request, response);
	}

	private void writeRateLimited(
			HttpServletRequest request,
			HttpServletResponse response,
			long retryAfterSeconds) throws IOException {
		response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
		errorWriter.write(
				request,
				response,
				HttpStatus.TOO_MANY_REQUESTS,
				"AUTH_RATE_LIMITED",
				"Too many authentication requests; retry later");
	}

	private RequestKey requestKey(HttpServletRequest request) {
		String remoteAddress = request.getRemoteAddr();
		String client = remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
		return new RequestKey(SecurityRequestPath.withinApplication(request), client);
	}

	@FunctionalInterface
	private interface LimitSelector {
		AuthRateLimitProperties.Limit select(AuthRateLimitProperties properties);
	}

	private record RequestKey(String path, String client) {
	}

}
