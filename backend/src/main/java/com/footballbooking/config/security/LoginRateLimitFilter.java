package com.footballbooking.config.security;

import java.io.IOException;
import java.time.Clock;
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
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LoginRateLimitFilter extends OncePerRequestFilter {

	private static final String LOGIN_PATH = "/api/auth/login";
	private static final int MAX_TRACKED_CLIENTS = 10_000;

	private final LoginRateLimitProperties properties;
	private final SecurityErrorWriter errorWriter;
	private final Clock clock;
	private final ConcurrentMap<String, RequestWindow> windows = new ConcurrentHashMap<>();

	public LoginRateLimitFilter(
			LoginRateLimitProperties properties,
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
				|| !LOGIN_PATH.equals(SecurityRequestPath.withinApplication(request));
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		long windowMillis = properties.window().toMillis();
		long currentWindow = clock.millis() / windowMillis;
		AtomicBoolean accepted = new AtomicBoolean(false);
		windows.compute(clientKey(request), (key, existing) -> {
			if (existing == null || existing.windowNumber() != currentWindow) {
				accepted.set(true);
				return new RequestWindow(currentWindow, 1);
			}
			if (existing.requestCount() < properties.maxRequests()) {
				accepted.set(true);
				return new RequestWindow(currentWindow, existing.requestCount() + 1);
			}
			return existing;
		});

		if (!accepted.get()) {
			long retryAfterSeconds = Math.max(
					1,
					((currentWindow + 1) * windowMillis - clock.millis() + 999) / 1000);
			response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
			errorWriter.write(
					request,
					response,
					HttpStatus.TOO_MANY_REQUESTS,
					"LOGIN_RATE_LIMITED",
					"Too many login requests; retry later");
			return;
		}

		if (windows.size() > MAX_TRACKED_CLIENTS) {
			windows.entrySet().removeIf(entry -> entry.getValue().windowNumber() < currentWindow);
		}
		filterChain.doFilter(request, response);
	}

	private String clientKey(HttpServletRequest request) {
		String remoteAddress = request.getRemoteAddr();
		String key = remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
		if (windows.size() >= MAX_TRACKED_CLIENTS && !windows.containsKey(key)) {
			return "overflow";
		}
		return key;
	}

	private record RequestWindow(long windowNumber, int requestCount) {
	}
}
