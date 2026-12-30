package com.liveauction.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.liveauction.Browser;
import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;
import com.liveauction.auction.AuctionNotFoundException;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.bidding.internal.PlaceBidHandler;

@IntegrationTest
class NightlyResetIT {

	@LocalServerPort
	int port;

	@Autowired
	NightlyReset reset;

	@Autowired
	PlaceBidHandler placeBid;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	@Test
	void removesEverythingFromVisitorsAndIsNotEmptyAfterwards() {
		var ana = new Browser(port).enterAsDemoBidder();
		var auctionId = anOpenAuction();
		ana.postJson("/api/auctions/" + auctionId + "/bids",
				"{\"amountCents\": 10000, \"clientBidId\": \"%s\"}".formatted(UUID.randomUUID()));
		assertThat(count("bids")).isPositive();

		reset.run();

		assertThat(count("bids")).isZero();
		assertThat(count("auctions")).isEqualTo(4);
		assertThat(count("users WHERE role = 'DEMO'")).isZero();
	}

	/** A session of a deleted user would let the browser send bids that the database must refuse. */
	@Test
	void logsDemoUsersOut() {
		var ana = new Browser(port).enterAsDemoBidder();
		assertThat(ana.get("/api/auth/me").statusCode()).isEqualTo(200);

		reset.run();

		assertThat(ana.get("/api/auth/me").statusCode()).isEqualTo(204);
		assertThat(ana.enterAsDemoBidder().get("/api/auth/me").statusCode()).isEqualTo(200);
	}

	@Test
	void keepsRealUsers() {
		var id = data.user("Ana");

		reset.run();

		assertThat(count("users WHERE id = " + id)).isEqualTo(1);
	}

	/** A page that stays open over night must not suddenly show another auction under the same address. */
	@Test
	void neverUsesAnOldAuctionNumberAgain() {
		var before = anOpenAuction();

		reset.run();

		assertThat(jdbc.sql("SELECT MIN(id) FROM auctions").query(Long.class).single()).isGreaterThan(before);
	}

	/** Two transactions that lock the same tables in a different order would block each other. */
	@RepeatedTest(20)
	void worksWhilePeopleAreBidding() {
		var auctionId = anOpenAuction();
		var bids = IntStream.range(0, 20).mapToObj(i -> {
			var bidder = data.user("Bidder");
			return CompletableFuture.runAsync(() -> {
				try {
					placeBid.handle(new PlaceBidCommand(auctionId, bidder, 10_000 + i * 500, UUID.randomUUID()));
				}
				catch (AuctionNotFoundException ex) {
					// the reset was faster
				}
			});
		}).toList();

		CompletableFuture.runAsync(reset::run).join();
		CompletableFuture.allOf(bids.toArray(CompletableFuture[]::new)).join();

		assertThat(count("bids")).isZero();
	}

	private long anOpenAuction() {
		return data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));
	}

	private long count(String table) {
		return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Long.class).single();
	}

}
