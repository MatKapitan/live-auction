package com.liveauction.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Allows a few requests at once and then a steady pace, separately for each key. This is a "token
 * bucket", but instead of counting tokens it remembers one moment: when the bucket is full again.
 */
final class RateLimit {

	static final int CLEAN_UP_EVERY = 1000;

	private final Map<String, Instant> fullAgainAt = new HashMap<>();

	private final Duration pause;

	private final Duration burst;

	private final Clock clock;

	private int calls;

	/**
	 * @param atOnce how many requests may come together
	 * @param pause how long it takes until one more is allowed
	 */
	RateLimit(int atOnce, Duration pause, Clock clock) {
		this.pause = pause;
		this.burst = pause.multipliedBy(atOnce);
		this.clock = clock;
	}

	/** @return zero if the request is allowed, otherwise how long to wait */
	synchronized Duration tryAcquire(String key) {
		var now = this.clock.instant();
		if (++this.calls % CLEAN_UP_EVERY == 0) {
			this.fullAgainAt.values().removeIf(full -> !full.isAfter(now));
		}
		var full = this.fullAgainAt.getOrDefault(key, now);
		var fullAfterThis = (full.isAfter(now) ? full : now).plus(this.pause);
		var wait = Duration.between(now.plus(this.burst), fullAfterThis);
		if (wait.isPositive()) {
			return wait;
		}
		this.fullAgainAt.put(key, fullAfterThis);
		return Duration.ZERO;
	}

	synchronized int size() {
		return this.fullAgainAt.size();
	}

}
