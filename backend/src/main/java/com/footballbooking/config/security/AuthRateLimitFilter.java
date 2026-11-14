package com.footballbooking.config.security;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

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
	private final Clock clock;
	private final ConcurrentMap<RequestKey, RequestWindow> windows = new ConcurrentHashMap<>();

	public AuthRateLimitFilter(
			AuthRateLimitProperties properties,
			SecurityErrorWriter errorWriter,
			Clock clock) {
		this.properties = properties;
		this.errorWriter = errorWriter;
		this.clock = clock;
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
		long windowMillis = limit.window().toMillis();
		long now = clock.millis();
		long currentWindow = now / windowMillis;
		RequestKey key = requestKey(request);
		if (!ensureCapacity(key, now)) {
			writeRateLimited(request, response, 1);
			return;
		}

		AtomicBoolean accepted = new AtomicBoolean(false);
		windows.compute(key, (ignored, existing) -> {
			if (existing == null || existing.windowNumber() != currentWindow) {
				accepted.set(true);
				return new RequestWindow(currentWindow, 1, (currentWindow + 1) * windowMillis);
			}
			if (existing.requestCount() < limit.maxRequests()) {
				accepted.set(true);
				return new RequestWindow(currentWindow, existing.requestCount() + 1, existing.expiresAtMillis());
			}
			return existing;
		});

		if (!accepted.get()) {
			long retryAfterSeconds = Math.max(
					1,
					((currentWindow + 1) * windowMillis - now + 999) / 1000);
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

	private boolean ensureCapacity(RequestKey requestedKey, long now) {
		if (windows.size() < properties.maxTrackedKeys() || windows.containsKey(requestedKey)) {
			return true;
		}
		windows.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis() <= now);
		return windows.size() < properties.maxTrackedKeys() || windows.containsKey(requestedKey);
	}

	@FunctionalInterface
	private interface LimitSelector {
		AuthRateLimitProperties.Limit select(AuthRateLimitProperties properties);
	}

	private record RequestKey(String path, String client) {
	}

	private record RequestWindow(long windowNumber, int requestCount, long expiresAtMillis) {
	}

}
