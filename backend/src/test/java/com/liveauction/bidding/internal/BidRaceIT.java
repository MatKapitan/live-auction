package com.liveauction.bidding.internal;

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

import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;
import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.PlaceBidCommand;

/**
 * The most important test of the project: 200 people bid on one auction at the same moment, and
 * exactly one of them wins. It runs 100 times, because a race can hide behind a lucky run.
 */
@IntegrationTest
class BidRaceIT {

	private static final int BIDDERS = 200;

	private static final long START_PRICE = 10_000;

	private static final long STEP = 500;

	private static List<Long> bidders;

	@Autowired
	PlaceBidHandler handler;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	record StoredBid(long bidderId, long amountCents, long auctionVersion) {
	}

	record StoredAuction(long currentPriceCents, Long currentBidderId, long version) {
	}

	@RepeatedTest(100)
	void twoHundredBidsAtOnceHaveExactlyOneWinner() throws Exception {
		var auctionId = data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));

		var answers = bidAllAtOnce(auctionId);

		var accepted = answers.stream().filter(BidResult.Accepted.class::isInstance).count();
		var rejected = answers.stream().filter(BidResult.Rejected.class::isInstance).count();
		var busy = answers.stream().filter("busy"::equals).count();
		assertThat(accepted + rejected + busy).isEqualTo(BIDDERS);
		assertThat(accepted).isPositive();

		var stored = jdbc.sql("""
				SELECT bidder_id, amount_cents, auction_version FROM bids
				WHERE auction_id = ? ORDER BY auction_version, id
				""").param(auctionId).query(StoredBid.class).list();
		assertThat(stored).as("every accepted bid is saved, and nothing else").hasSize((int) accepted);

		for (int i = 1; i < stored.size(); i++) {
			assertThat(stored.get(i).amountCents()).as("each bid beats the one before it by the minimum step")
				.isGreaterThanOrEqualTo(stored.get(i - 1).amountCents() + STEP);
			assertThat(stored.get(i).auctionVersion()).as("no two bids were accepted on the same version")
				.isEqualTo(stored.get(i - 1).auctionVersion() + 1);
		}

		var auction = jdbc.sql("SELECT current_price_cents, current_bidder_id, version FROM auctions WHERE id = ?")
			.param(auctionId)
			.query(StoredAuction.class)
			.single();
		assertThat(auction).as("the last accepted bid is the winning one")
			.isEqualTo(new StoredAuction(stored.getLast().amountCents(), stored.getLast().bidderId(), accepted));
	}

	private List<Object> bidAllAtOnce(long auctionId) throws Exception {
		if (bidders == null) {
			bidders = IntStream.range(0, BIDDERS).mapToObj(i -> data.user("Bidder " + i)).toList();
		}
		var amounts = new ArrayList<>(IntStream.range(0, BIDDERS).mapToObj(i -> START_PRICE + i * STEP).toList());
		Collections.shuffle(amounts);

		var start = new CountDownLatch(1);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var futures = new ArrayList<Future<Object>>();
			for (int i = 0; i < BIDDERS; i++) {
				var command = new PlaceBidCommand(auctionId, bidders.get(i), amounts.get(i), UUID.randomUUID());
				futures.add(executor.submit(() -> {
					start.await();
					try {
						return handler.handle(command);
					}
					catch (OptimisticLockingFailureException ex) {
						return "busy";
					}
				}));
			}
			start.countDown();
			var answers = new ArrayList<Object>();
			for (var future : futures) {
				answers.add(future.get());
			}
			return answers;
		}
	}

}
