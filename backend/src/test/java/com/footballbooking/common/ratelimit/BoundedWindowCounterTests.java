package com.footballbooking.common.ratelimit;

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

class BoundedWindowCounterTests {
	@Test void fullTableKeepsExistingQuotasAndOnlyReclaimsExpiredKeys() {
		Clock clock = mock(Clock.class);
		when(clock.millis()).thenReturn(999L);
		var counter = new BoundedWindowCounter<String>(clock, 2);
		assertThat(counter.retryAfterSeconds("long", 2, 60_000)).isZero();
		assertThat(counter.retryAfterSeconds("short", 1, 1000)).isZero();
		assertThat(counter.retryAfterSeconds("blocked", 1, 1000)).isEqualTo(1);
		assertThat(counter.retryAfterSeconds("long", 2, 60_000)).isZero();
		assertThat(counter.retryAfterSeconds("long", 2, 60_000)).isEqualTo(60);
		when(clock.millis()).thenReturn(1000L);
		assertThat(counter.retryAfterSeconds("new", 1, 1000)).isZero();
		assertThat(counter.retryAfterSeconds("long", 2, 60_000)).isEqualTo(59);
		assertThat(counter.retryAfterSeconds("short", 1, 1000)).isEqualTo(1);
		when(clock.millis()).thenReturn(60_000L);
		assertThat(counter.retryAfterSeconds("long", 2, 60_000)).isZero();
	}

	@Test void concurrentNewKeysCannotExceedCapacity() throws Exception {
		var counter = new BoundedWindowCounter<Integer>(Clock.fixed(Instant.EPOCH, ZoneOffset.UTC), 2);
		var ready = new CountDownLatch(8);
		var start = new CountDownLatch(1);
		var results = new ArrayList<Future<Long>>();
		try (var pool = Executors.newFixedThreadPool(8)) {
			try {
				for (int i = 0; i < 8; i++) {
					int key = i;
					results.add(pool.submit(() -> {
						ready.countDown();
						start.await();
						return counter.retryAfterSeconds(key, 1, 60_000);
					}));
				}
				assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
			} finally {
				start.countDown();
			}
			int admitted = 0;
			for (var result : results) {
				if (result.get(10, TimeUnit.SECONDS) == 0) admitted++;
			}
			assertThat(admitted).isEqualTo(2);
		}
	}
}
