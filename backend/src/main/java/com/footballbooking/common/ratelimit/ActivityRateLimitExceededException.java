package com.footballbooking.common.ratelimit;

import org.springframework.http.HttpStatus;

import com.footballbooking.common.exception.BusinessException;

public class ActivityRateLimitExceededException extends BusinessException {

	private final long retryAfterSeconds;

	public ActivityRateLimitExceededException(long retryAfterSeconds) {
		super(
				"ACTIVITY_RATE_LIMITED",
				"Too many requests for this action; retry later",
				HttpStatus.TOO_MANY_REQUESTS);
		this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
	}

	public long getRetryAfterSeconds() {
		return retryAfterSeconds;
	}
}
