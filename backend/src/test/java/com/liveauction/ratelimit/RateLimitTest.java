package com.liveauction.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.liveauction.TestClock;

class RateLimitTest {

	private final TestClock clock = new TestClock();

	private final RateLimit limit = new RateLimit(3, Duration.ofSeconds(10), clock);

	@Test
	void allowsAShortBurstAndThenSaysHowLongToWait() {
		assertThat(limit.tryAcquire("ana")).isZero();
		assertThat(limit.tryAcquire("ana")).isZero();
		assertThat(limit.tryAcquire("ana")).isZero();

		assertThat(limit.tryAcquire("ana")).isEqualTo(Duration.ofSeconds(10));
		clock.advance(Duration.ofSeconds(4));
		assertThat(limit.tryAcquire("ana")).isEqualTo(Duration.ofSeconds(6));
	}

	@Test
	void allowsOneMoreAfterEachPause() {
		useUp("ana");

		clock.advance(Duration.ofSeconds(10));

		assertThat(limit.tryAcquire("ana")).isZero();
		assertThat(limit.tryAcquire("ana")).isPositive();
	}

	@Test
	void aLongPauseDoesNotSaveUpMoreThanOneBurst() {
		useUp("ana");

		clock.advance(Duration.ofDays(1));
		useUp("ana");

		assertThat(limit.tryAcquire("ana")).isPositive();
	}

	@Test
	void everybodyHasTheirOwnLimit() {
		useUp("ana");

		assertThat(limit.tryAcquire("marko")).isZero();
	}

	/** Otherwise an attacker with many addresses could fill the memory. */
	@Test
	void forgetsVisitorsWhoAreAllowedEverythingAgain() {
		for (int i = 0; i < 5000; i++) {
			limit.tryAcquire("visitor " + i);
		}
		clock.advance(Duration.ofMinutes(1));

		for (int i = 0; i < RateLimit.CLEAN_UP_EVERY; i++) {
			limit.tryAcquire("ana");
		}

		assertThat(limit.size()).isEqualTo(1);
	}

	@Test
	void countsCorrectlyWhenRequestsArriveTogether() {
		var allowed = new AtomicInteger();
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			for (int i = 0; i < 500; i++) {
				executor.submit(() -> {
					if (limit.tryAcquire("ana").isZero()) {
						allowed.incrementAndGet();
					}
				});
			}
		}

		assertThat(allowed).hasValue(3);
	}

	private void useUp(String key) {
		for (int i = 0; i < 3; i++) {
			assertThat(limit.tryAcquire(key)).isZero();
		}
	}

}
