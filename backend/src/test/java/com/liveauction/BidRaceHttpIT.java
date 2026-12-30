package com.liveauction;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

/** The bid race again, but the way real users do it: logged in, over HTTP, through every filter. */
@IntegrationTest
class BidRaceHttpIT {

	private static List<Browser> browsers;

	@LocalServerPort
	int port;

	@Autowired
	OneWinnerCheck oneWinner;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	long auctionId;

	@BeforeEach
	void createAuction() {
		if (browsers == null) {
			browsers = IntStream.range(0, 20).parallel().mapToObj(i -> new Browser(port).enterAsDemoBidder()).toList();
		}
		clock.advance(Duration.ofSeconds(10)); // the limit is one bid per second for each user
		auctionId = data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));
	}

	@RepeatedTest(10)
	void twentyLoggedInBiddersHaveExactlyOneWinner() throws Exception {
		var statuses = bidAllAtOnce(browsers);

		assertThat(statuses).hasSize(20).containsAnyOf(201).isSubsetOf(201, 409, 503);
		oneWinner.check(auctionId, statuses.stream().filter(status -> status == 201).count());
	}

	/**
	 * A bid can lose a race only when another bid is accepted. With 8 bidders that happens at most 7
	 * times, and a bid is tried 9 times. So nobody may hear "very busy", if the retry really works.
	 */
	@RepeatedTest(10)
	void aBidThatLosesARaceIsTriedAgainWithTheNewPrice() throws Exception {
		var statuses = bidAllAtOnce(browsers.subList(0, 8));

		assertThat(statuses).hasSize(8).isSubsetOf(201, 409);
		oneWinner.check(auctionId, statuses.stream().filter(status -> status == 201).count());
	}

	private List<Integer> bidAllAtOnce(List<Browser> bidders) throws Exception {
		var amounts = new ArrayList<>(IntStream.range(0, bidders.size()).mapToObj(i -> 10_000 + i * 500).toList());
		Collections.shuffle(amounts);
		var start = new CountDownLatch(1);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var futures = new ArrayList<Future<Integer>>();
			for (int i = 0; i < bidders.size(); i++) {
				var browser = bidders.get(i);
				var bid = "{\"amountCents\": %d, \"clientBidId\": \"%s\"}".formatted(amounts.get(i), UUID.randomUUID());
				futures.add(executor.submit(() -> {
					start.await();
					return browser.postJson("/api/auctions/" + auctionId + "/bids", bid).statusCode();
				}));
			}
			start.countDown();
			var statuses = new ArrayList<Integer>();
			for (var future : futures) {
				statuses.add(future.get());
			}
			return statuses;
		}
	}

}
