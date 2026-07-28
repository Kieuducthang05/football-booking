package com.footballbooking.common.ratelimit;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.stereotype.Service;

import com.footballbooking.config.security.CurrentUserProvider;

@Service
public class ActivityRateLimitService {

	private final ActivityRateLimitProperties properties;
	private final CurrentUserProvider currentUserProvider;
	private final Clock clock;
	private final ConcurrentMap<RateLimitKey, RequestWindow> windows = new ConcurrentHashMap<>();

	public ActivityRateLimitService(
			ActivityRateLimitProperties properties,
			CurrentUserProvider currentUserProvider,
			Clock clock) {
		this.properties = properties;
		this.currentUserProvider = currentUserProvider;
		this.clock = clock;
	}

	public void check(ActivityRateLimitAction action) {
		check(action, currentUserProvider.requireUserId());
	}

	public void check(ActivityRateLimitAction action, Long userId) {
		if (!properties.enabled()) {
			return;
		}
		ActivityRateLimitProperties.Limit limit = properties.limitFor(action);
		long windowMillis = limit.window().toMillis();
		long now = clock.millis();
		long currentWindow = now / windowMillis;
		RateLimitKey key = new RateLimitKey(action, userId);
		ensureCapacity(key, now);

		AtomicBoolean accepted = new AtomicBoolean(false);
		windows.compute(key, (ignored, existing) -> {
			if (existing == null || existing.windowNumber() != currentWindow) {
				accepted.set(true);
				return new RequestWindow(
						currentWindow,
						1,
						(currentWindow + 1) * windowMillis);
			}
			if (existing.requestCount() < limit.maxRequests()) {
				accepted.set(true);
				return new RequestWindow(
						currentWindow,
						existing.requestCount() + 1,
						existing.expiresAtMillis());
			}
			return existing;
		});
		if (!accepted.get()) {
			throw new ActivityRateLimitExceededException(
					retryAfterSeconds(currentWindow, windowMillis, now));
		}
	}

	private void ensureCapacity(RateLimitKey requestedKey, long now) {
		if (windows.size() < properties.maxTrackedKeys() || windows.containsKey(requestedKey)) {
			return;
		}
		windows.entrySet().removeIf(
				entry -> entry.getValue().expiresAtMillis() <= now);
		if (windows.size() >= properties.maxTrackedKeys()
				&& !windows.containsKey(requestedKey)) {
			throw new ActivityRateLimitExceededException(1);
		}
	}

	private long retryAfterSeconds(long windowNumber, long windowMillis, long now) {
		return Math.max(1, ((windowNumber + 1) * windowMillis - now + 999) / 1000);
	}

	private record RateLimitKey(ActivityRateLimitAction action, Long userId) {
	}

	private record RequestWindow(
			long windowNumber,
			int requestCount,
			long expiresAtMillis) {
	}
}
