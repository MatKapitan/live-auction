package com.liveauction.demo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.liveauction.Browser;
import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;
import com.liveauction.auction.AuctionService;
import com.liveauction.auction.AuctionStatus;
import com.liveauction.auction.AuctionView;
import com.liveauction.auction.internal.AuctionLifecycleJob;

/** A visitor must never find an empty site. */
@IntegrationTest
class DemoAuctionsIT {

	@LocalServerPort
	int port;

	@Autowired
	DemoAuctionsJob job;

	@Autowired
	AuctionLifecycleJob lifecycle;

	@Autowired
	AuctionService auctions;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	@BeforeEach
	void startWithoutAuctions() {
		jdbc.sql("TRUNCATE bids, auctions").update();
	}

	@Test
	void opensFourDifferentAuctionsOnAnEmptySite() {
		job.run();

		assertThat(open()).hasSize(4).allMatch(auction -> auction.sellerName().equals("Auction house"));
		assertThat(open()).extracting(AuctionView::title).doesNotHaveDuplicates();
		assertThat(open()).extracting(AuctionView::endsAt).doesNotHaveDuplicates();
	}

	@Test
	void doesNothingWhenFourAreOpen() {
		job.run();
		var before = open();

		job.run();

		assertThat(open()).isEqualTo(before);
	}

	@Test
	void alwaysHasFourAuctionsThatStillAcceptBids() {
		for (int minute = 0; minute < 180; minute++) {
			job.run();
			var now = clock.instant();
			assertThat(open()).filteredOn(auction -> auction.endsAt().isAfter(now)).hasSize(4);
			clock.advance(Duration.ofMinutes(1));
			lifecycle.run();
		}
	}

	/** Otherwise a visitor could push our auctions away with four bad ones. */
	@Test
	void doesNotCountTheAuctionsOfVisitors() {
		for (int i = 0; i < 4; i++) {
			data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));
		}

		job.run();

		assertThat(open()).hasSize(8);
	}

	@RepeatedTest(10)
	void twoAppCopiesDoNotOpenTooMany() {
		CompletableFuture.allOf(CompletableFuture.runAsync(job::run), CompletableFuture.runAsync(job::run)).join();

		assertThat(open()).hasSize(4);
	}

	@Test
	void nobodyCanLogInAsTheAuctionHouse() {
		job.run();
		var browser = new Browser(port);
		browser.get("/api/auth/me");

		for (var guess : List.of("", "no-login", "{bcrypt}no-login")) {
			assertThat(browser.login("house@demo.invalid", guess).statusCode()).isEqualTo(401);
		}
	}

	private List<AuctionView> open() {
		return auctions.list(AuctionStatus.OPEN);
	}

}
