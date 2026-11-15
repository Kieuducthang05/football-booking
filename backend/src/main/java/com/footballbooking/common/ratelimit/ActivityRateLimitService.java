package com.footballbooking.common.ratelimit;

import java.time.Clock;

import org.springframework.stereotype.Service;

import com.footballbooking.config.security.CurrentUserProvider;

@Service
public class ActivityRateLimitService {

	private final ActivityRateLimitProperties properties;
	private final CurrentUserProvider currentUserProvider;
	private final BoundedWindowCounter<RateLimitKey> counter;

	public ActivityRateLimitService(
			ActivityRateLimitProperties properties,
			CurrentUserProvider currentUserProvider,
			Clock clock) {
		this.properties = properties;
		this.currentUserProvider = currentUserProvider;
		this.counter = new BoundedWindowCounter<>(clock, properties.maxTrackedKeys());
	}

	public void check(ActivityRateLimitAction action) {
		check(action, currentUserProvider.requireUserId());
	}

	public void check(ActivityRateLimitAction action, Long userId) {
		if (!properties.enabled()) {
			return;
		}
		ActivityRateLimitProperties.Limit limit = properties.limitFor(action);
		long retry = counter.retryAfterSeconds(new RateLimitKey(action, userId), limit.maxRequests(), limit.window().toMillis());
		if (retry > 0) throw new ActivityRateLimitExceededException(retry);
	}

	private record RateLimitKey(ActivityRateLimitAction action, Long userId) {
	}

}
