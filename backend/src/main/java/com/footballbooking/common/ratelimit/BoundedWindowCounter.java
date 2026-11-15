package com.footballbooking.common.ratelimit;

import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

/** A fixed window per key. Each live key has exactly one expiry entry. */
public final class BoundedWindowCounter<K> {
	private final Clock clock;
	private final int capacity;
	private final Map<K, Window<K>> windows = new HashMap<>();
	private final PriorityQueue<Window<K>> expiries =
			new PriorityQueue<>(Comparator.comparingLong(w -> w.expiresAt));

	public BoundedWindowCounter(Clock clock, int capacity) {
		this.clock = clock;
		this.capacity = capacity;
	}

	/** Returns zero when admitted, otherwise the existing Retry-After policy in seconds. */
	public synchronized long retryAfterSeconds(K key, int limit, long windowMillis) {
		long now = clock.millis();
		while (!expiries.isEmpty() && expiries.peek().expiresAt <= now) {
			windows.remove(expiries.remove().key);
		}
		var window = windows.get(key);
		if (window == null) {
			if (windows.size() >= capacity) return 1;
			window = new Window<>(key, now + (windowMillis - Math.floorMod(now, windowMillis)));
			windows.put(key, window);
			expiries.add(window);
		}
		if (window.count >= limit) return 1 + (window.expiresAt - now - 1) / 1000;
		window.count++;
		return 0;
	}

	private static final class Window<K> {
		final K key;
		final long expiresAt;
		int count;
		Window(K key, long expiresAt) {
			this.key = key;
			this.expiresAt = expiresAt;
		}
	}
}
