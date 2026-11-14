package com.footballbooking.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

class LoginWindowCounterTests {
	@Test void keepsTrackedQuotaSeparateFromOverflowAndResetsBothOnRollover() {
		Clock clock = mock(Clock.class);
		when(clock.millis()).thenReturn(59_001L);
		var counter = new LoginWindowCounter(clock, 60_000, 1, 2);
		assertThat(counter.retryAfterSeconds("A")).isZero();
		assertThat(counter.retryAfterSeconds("B")).isZero();
		assertThat(counter.retryAfterSeconds("C")).isZero();
		assertThat(counter.retryAfterSeconds("D")).isEqualTo(1);
		assertThat(counter.retryAfterSeconds("A")).isZero();
		assertThat(counter.retryAfterSeconds("A")).isEqualTo(1);
		when(clock.millis()).thenReturn(60_000L);
		assertThat(counter.retryAfterSeconds("D")).isZero();
		assertThat(counter.retryAfterSeconds("D")).isZero();
		assertThat(counter.retryAfterSeconds("D")).isEqualTo(60);
		assertThat(counter.retryAfterSeconds("A")).isZero();
	}

	@Test void concurrentDistinctClientsCannotExceedTrackedAndOverflowQuotas() throws Exception {
		var counter = new LoginWindowCounter(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), 60_000, 2, 1);
		var start = new CountDownLatch(1);
		var ready = new CountDownLatch(8);
		var results = new ArrayList<Future<Long>>();
		try (var pool = Executors.newFixedThreadPool(8)) {
			try {
				for (int i = 0; i < 8; i++) {
					String client = "client-" + i;
					results.add(pool.submit(() -> {
						ready.countDown();
						start.await();
						return counter.retryAfterSeconds(client);
					}));
				}
				assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
			} finally {
				start.countDown();
			}
			int admitted = 0;
			for (var result : results) {
				if (result.get(5, TimeUnit.SECONDS) == 0) admitted++;
			}
			assertThat(admitted).isEqualTo(3);
		}
	}
}
