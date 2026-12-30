package com.liveauction;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.liveauction.auction.CloseAuctionCommand;
import com.liveauction.auction.RejectReason;
import com.liveauction.auction.internal.CloseAuctionHandler;
import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.bidding.internal.PlaceBidHandler;

/** Bids arrive in the same moment in which the auction ends. The winner must be the last accepted bid. */
@IntegrationTest
class BidAgainstClosingIT {

	private static final int BIDDERS = 40;

	private static List<Long> bidders;

	private static int acceptedInAllRuns;

	private static int tooLateInAllRuns;

	@Autowired
	PlaceBidHandler placeBid;

	@Autowired
	CloseAuctionHandler closeAuction;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	record StoredAuction(String status, long currentPriceCents, Long currentBidderId) {
	}

	record StoredBid(long amountCents, long bidderId) {
	}

	@RepeatedTest(100)
	void theWinnerIsAlwaysTheLastAcceptedBid() throws Exception {
		if (bidders == null) {
			bidders = IntStream.range(0, BIDDERS).mapToObj(i -> data.user("Bidder " + i)).toList();
		}
		var end = clock.instant().plus(Duration.ofMinutes(1));
		var auctionId = data.auction("OPEN", clock.instant(), end);

		var answers = bidWhileTheAuctionCloses(auctionId);

		var accepted = answers.stream().filter(BidResult.Accepted.class::isInstance).count();
		var stored = jdbc.sql("SELECT amount_cents, bidder_id FROM bids WHERE auction_id = ? ORDER BY auction_version")
			.param(auctionId)
			.query(StoredBid.class)
			.list();
		assertThat(stored).hasSize((int) accepted);
		var auction = jdbc.sql("SELECT status, current_price_cents, current_bidder_id FROM auctions WHERE id = ?")
			.param(auctionId)
			.query(StoredAuction.class)
			.single();
		assertThat(auction).isEqualTo(stored.isEmpty() ? new StoredAuction("CLOSED", 10_000, null)
				: new StoredAuction("CLOSED", stored.getLast().amountCents(), stored.getLast().bidderId()));

		acceptedInAllRuns += (int) accepted;
		tooLateInAllRuns += (int) answers.stream()
			.filter(answer -> answer instanceof BidResult.Rejected rejected
					&& rejected.reason() == RejectReason.AUCTION_CLOSED)
			.count();
	}

	/** Without this check the test could pass because closing always came first, or always last. */
	@AfterAll
	static void bothSidesWonSometimes() {
		assertThat(acceptedInAllRuns).as("bids before the end").isPositive();
		assertThat(tooLateInAllRuns).as("bids after the end").isPositive();
	}

	private List<Object> bidWhileTheAuctionCloses(long auctionId) throws Exception {
		var start = new CountDownLatch(1);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var futures = new ArrayList<Future<Object>>();
			for (int i = 0; i < BIDDERS; i++) {
				var command = new PlaceBidCommand(auctionId, bidders.get(i), 10_000 + i * 500L, UUID.randomUUID());
				futures.add(executor.submit(() -> {
					start.await();
					Thread.sleep(Duration.ofMillis(ThreadLocalRandom.current().nextInt(10)));
					try {
						return placeBid.handle(command);
					}
					catch (OptimisticLockingFailureException ex) {
						return "busy";
					}
				}));
			}
			var closing = executor.submit(() -> {
				start.await();
				Thread.sleep(Duration.ofMillis(5));
				clock.advance(Duration.ofMinutes(1));
				// If a bid holds the row right now, the job skips the auction and tries again later.
				while (!closeAuction.handle(new CloseAuctionCommand(auctionId))) {
					Thread.sleep(Duration.ofMillis(1));
				}
				return null;
			});
			start.countDown();
			closing.get();
			var answers = new ArrayList<Object>();
			for (var future : futures) {
				answers.add(future.get());
			}
			return answers;
		}
	}

}
