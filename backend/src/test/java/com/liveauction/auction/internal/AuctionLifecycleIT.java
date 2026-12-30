package com.liveauction.auction.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;
import com.liveauction.auction.AuctionStatus;
import com.liveauction.auction.CloseAuctionCommand;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.bidding.internal.PlaceBidHandler;

@IntegrationTest
class AuctionLifecycleIT {

	private static final Duration MINUTE = Duration.ofMinutes(1);

	@Autowired
	AuctionLifecycleJob job;

	@Autowired
	AuctionRepository auctions;

	@Autowired
	OpenAuctionHandler openAuction;

	@Autowired
	CloseAuctionHandler closeAuction;

	@Autowired
	PlaceBidHandler placeBid;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	Instant now;

	@BeforeEach
	void startWithoutAuctions() {
		jdbc.sql("TRUNCATE bids, auctions").update();
		now = clock.instant();
	}

	@Test
	void opensAnAuctionWhenItsStartTimeComes() {
		var id = data.auction("SCHEDULED", now.plus(MINUTE), now.plus(MINUTE.multipliedBy(5)));

		assertThat(job.openDue()).isZero();
		clock.advance(MINUTE);
		assertThat(job.openDue()).isEqualTo(1);

		assertThat(auctions.findById(id).orElseThrow().getStatus()).isEqualTo(AuctionStatus.OPEN);
	}

	@Test
	void closesAnEndedAuctionAndKeepsTheWinner() {
		var id = data.auction("OPEN", now, now.plus(MINUTE));
		var ana = data.user("Ana");
		placeBid.handle(new PlaceBidCommand(id, ana, 10_000, UUID.randomUUID()));

		assertThat(job.closeEnded()).isZero();
		clock.advance(MINUTE);
		assertThat(job.closeEnded()).isEqualTo(1);

		var closed = auctions.findById(id).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(AuctionStatus.CLOSED);
		assertThat(closed.getCurrentBidderId()).isEqualTo(ana);
		assertThat(closed.getVersion()).as("closing raises the version too").isEqualTo(2);
	}

	@Test
	void closesAnAuctionWithoutBidsWithoutAWinner() {
		var id = data.auction("OPEN", now, now.plus(MINUTE));
		clock.advance(MINUTE);

		job.closeEnded();

		var closed = auctions.findById(id).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(AuctionStatus.CLOSED);
		assertThat(closed.getCurrentBidderId()).isNull();
	}

	@Test
	void anAuctionThatWasMissedCompletelyIsOpenedAndClosedInOneRun() {
		var id = data.auction("SCHEDULED", now.plus(MINUTE), now.plus(MINUTE.multipliedBy(2)));
		clock.advance(Duration.ofHours(1)); // the app was not running

		job.run();

		assertThat(auctions.findById(id).orElseThrow().getStatus()).isEqualTo(AuctionStatus.CLOSED);
	}

	@RepeatedTest(10)
	void twoAppCopiesCloseEachAuctionOnlyOnce() {
		for (int i = 0; i < 30; i++) {
			data.auction("OPEN", now, now.plus(MINUTE));
		}
		clock.advance(MINUTE);

		var firstCopy = CompletableFuture.supplyAsync(job::closeEnded);
		var secondCopy = CompletableFuture.supplyAsync(job::closeEnded);

		assertThat(firstCopy.join() + secondCopy.join()).isEqualTo(30);
		assertThat(auctions.findAll()).hasSize(30)
			.allMatch(auction -> auction.getStatus() == AuctionStatus.CLOSED && auction.getVersion() == 1);
	}

	@Test
	void oneBrokenAuctionDoesNotStopTheOthers() {
		var broken = data.auction("OPEN", now, now.plus(MINUTE));
		var healthy = data.auction("OPEN", now, now.plus(MINUTE.multipliedBy(2)));
		clock.advance(MINUTE.multipliedBy(2));
		var closeWithOneFailure = mock(CloseAuctionHandler.class);
		when(closeWithOneFailure.handle(any()))
			.thenAnswer(call -> closeAuction.handle(call.<CloseAuctionCommand>getArgument(0)));
		when(closeWithOneFailure.handle(new CloseAuctionCommand(broken))).thenThrow(new IllegalStateException("broken"));

		var closed = new AuctionLifecycleJob(auctions, openAuction, closeWithOneFailure, clock).closeEnded();

		assertThat(closed).isEqualTo(1);
		assertThat(auctions.findById(healthy).orElseThrow().getStatus()).isEqualTo(AuctionStatus.CLOSED);
	}

}
