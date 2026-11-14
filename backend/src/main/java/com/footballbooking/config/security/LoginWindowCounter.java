package com.footballbooking.config.security;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/** Fixed-window quotas for one backend. Untracked clients share a separate quota. */
final class LoginWindowCounter {
	private final Clock clock;
	private final long windowMillis;
	private final int capacity;
	private final int limit;
	private final Map<String, Integer> counts = new HashMap<>();
	private long window = Long.MIN_VALUE;
	private int overflow;

	LoginWindowCounter(Clock clock, long windowMillis, int capacity, int limit) {
		this.clock = clock;
		this.windowMillis = windowMillis;
		this.capacity = capacity;
		this.limit = limit;
	}

	/** Zero means admitted; otherwise return seconds until rollover. */
	synchronized long retryAfterSeconds(String client) {
		long now = clock.millis();
		long current = Math.floorDiv(now, windowMillis);
		if (window != current) {
			counts.clear();
			overflow = 0;
			window = current;
		}
		Integer count = counts.get(client);
		if (count != null || counts.size() < capacity) {
			if (count == null || count < limit) {
				counts.put(client, count == null ? 1 : count + 1);
				return 0;
			}
		} else if (overflow < limit) {
			overflow++;
			return 0;
		}
		long remaining = windowMillis - Math.floorMod(now, windowMillis);
		return 1 + (remaining - 1) / 1000;
	}
}
