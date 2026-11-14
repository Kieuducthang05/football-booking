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
	void bindsUploadQuotaFromApplicationConfiguration() throws Exception {
		var environment = new org.springframework.core.env.StandardEnvironment();
		var sources = new org.springframework.boot.env.YamlPropertySourceLoader().load(
				"application", new org.springframework.core.io.ClassPathResource("application.yaml"));
		sources.forEach(source -> environment.getPropertySources().addLast(source));
		var properties = org.springframework.boot.context.properties.bind.Binder.get(environment)
				.bind("app.security.activity-rate-limit", ActivityRateLimitProperties.class).get();
		assertThat(properties.limitFor(ActivityRateLimitAction.FILE_UPLOAD).maxRequests()).isPositive();
		assertThat(properties.limitFor(ActivityRateLimitAction.FILE_UPLOAD).window()).isPositive();
		assertThat(properties.limitFor(ActivityRateLimitAction.ACCOUNT_SECURITY).maxRequests()).isPositive();
		assertThat(properties.limitFor(ActivityRateLimitAction.ACCOUNT_SECURITY).window()).isPositive();
	}

	@Test
	void mapsSharePostToItsDedicatedLimit() {
		ActivityRateLimitProperties.Limit defaultLimit =
				new ActivityRateLimitProperties.Limit(10, Duration.ofMinutes(1));
		ActivityRateLimitProperties.Limit shareLimit =
				new ActivityRateLimitProperties.Limit(3, Duration.ofHours(1));
		ActivityRateLimitProperties properties = new ActivityRateLimitProperties(
				true,
				100,
				defaultLimit,
				defaultLimit,
				shareLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit,
				defaultLimit, null);

		assertThat(properties.limitFor(ActivityRateLimitAction.SHARE_POST))
				.isSameAs(shareLimit);
	}

	@org.junit.jupiter.params.ParameterizedTest
	@org.junit.jupiter.params.provider.EnumSource(value = ActivityRateLimitAction.class, names = {"CREATE_POST", "ACCOUNT_SECURITY"})
	void rejectsRequestsOverLimitAndAcceptsAgainInNextWindow(ActivityRateLimitAction action) {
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
				limit,
				limit,
				limit, limit);
		ActivityRateLimitService service =
				new ActivityRateLimitService(properties, currentUserProvider, clock);

		service.check(action);
		service.check(action);

		assertThatThrownBy(() -> service.check(action))
				.isInstanceOfSatisfying(
						ActivityRateLimitExceededException.class,
						exception -> assertThat(exception.getRetryAfterSeconds()).isEqualTo(60));

		clock.advance(Duration.ofMinutes(1));
		service.check(action);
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
