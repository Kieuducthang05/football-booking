package com.footballbooking.common.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.footballbooking.config.security.CurrentUserProvider;

class ActivityRateLimitServiceTests {

	@Test
	void rejectsRequestsOverLimitAndAcceptsAgainInNextWindow() {
		MutableClock clock = new MutableClock(Instant.parse("2026-07-28T12:00:00Z"));
		CurrentUserProvider currentUserProvider = Mockito.mock(CurrentUserProvider.class);
		when(currentUserProvider.requireUserId()).thenReturn(42L);
		ActivityRateLimitProperties.Limit limit =
				new ActivityRateLimitProperties.Limit(2, Duration.ofMinutes(1));
		ActivityRateLimitProperties properties = new ActivityRateLimitProperties(
				true,
				100,
				limit,
				limit,
				limit,
				limit,
				limit,
				limit,
				limit,
				limit,
				limit,
				limit);
		ActivityRateLimitService service =
				new ActivityRateLimitService(properties, currentUserProvider, clock);

		service.check(ActivityRateLimitAction.CREATE_POST);
		service.check(ActivityRateLimitAction.CREATE_POST);

		assertThatThrownBy(() -> service.check(ActivityRateLimitAction.CREATE_POST))
				.isInstanceOfSatisfying(
						ActivityRateLimitExceededException.class,
						exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(60));

		clock.advance(Duration.ofMinutes(1));
		service.check(ActivityRateLimitAction.CREATE_POST);
	}

	private static final class MutableClock extends Clock {

		private Instant current;

		private MutableClock(Instant current) {
			this.current = current;
		}

		private void advance(Duration duration) {
			current = current.plus(duration);
		}

		@Override
		public ZoneId getZone() {
			return ZoneId.of("UTC");
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return this;
		}

		@Override
		public Instant instant() {
			return current;
		}
	}
}
