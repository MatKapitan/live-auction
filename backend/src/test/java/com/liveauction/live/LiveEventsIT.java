package com.liveauction.live;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;
import com.liveauction.auction.CloseAuctionCommand;
import com.liveauction.auction.internal.CloseAuctionHandler;
import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.bidding.internal.PlaceBidHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.entry;

@IntegrationTest
class LiveEventsIT {

	@LocalServerPort
	int port;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	@Autowired
	PlaceBidHandler placeBid;

	@Autowired
	CloseAuctionHandler closeAuction;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TransactionTemplate transaction;

	long auction;

	long ana;

	@BeforeEach
	void openAuction() {
		var now = this.clock.instant();
		this.auction = this.data.auction("OPEN", now.minusSeconds(60), now.plusSeconds(3600));
		this.ana = this.data.user("Ana");
	}

	@Test
	void everybodyWhoWatchesSeesAnAcceptedBid() throws Exception {
		try (var one = new LiveViewer(this.port).watch(this.auction);
				var two = new LiveViewer(this.port).watch(this.auction)) {
			var bid = (BidResult.Accepted) bid(this.ana, 10_000);

			var event = one.next();
			assertThat(JsonPath.<Map<String, Object>>read(event, "$")).contains(entry("type", "BidPlaced"),
					entry("auctionId", (int) this.auction), entry("version", (int) bid.version()),
					entry("bidId", (int) bid.bidId()), entry("bidderId", (int) this.ana), entry("bidderName", "Ana"),
					entry("amountCents", 10_000), entry("minimumNextCents", 10_500),
					entry("maximumNextCents", 510_500),
					entry("endsAt", this.clock.instant().plusSeconds(3600).toString()),
					entry("occurredAt", this.clock.instant().toString()))
				.containsKey("eventId")
				.hasSize(12);
			assertThat(two.next()).isEqualTo(event);
		}
	}

	@Test
	void everybodyWhoWatchesSeesTheWinner() throws Exception {
		bid(this.ana, 10_000);
		try (var viewer = new LiveViewer(this.port).watch(this.auction)) {
			close();

			assertThat(JsonPath.<Map<String, Object>>read(viewer.next(), "$")).contains(
					entry("type", "AuctionClosed"), entry("auctionId", (int) this.auction), entry("version", 2),
					entry("winnerId", (int) this.ana), entry("winnerName", "Ana"), entry("finalPriceCents", 10_000),
					entry("occurredAt", this.clock.instant().toString()))
				.containsKey("eventId")
				.hasSize(8);
		}
	}

	@Test
	void anAuctionWithoutBidsClosesWithoutWinner() throws Exception {
		try (var viewer = new LiveViewer(this.port).watch(this.auction)) {
			close();

			assertThat(JsonPath.<Map<String, Object>>read(viewer.next(), "$"))
				.contains(entry("type", "AuctionClosed"), entry("winnerId", null), entry("winnerName", null));
		}
	}

	@Test
	void onlyAcceptedBidsAreSentAndEachOnlyOnce() throws Exception {
		try (var viewer = new LiveViewer(this.port).watch(this.auction)) {
			var first = new PlaceBidCommand(this.auction, this.ana, 10_000, UUID.randomUUID());
			this.placeBid.handle(first);
			this.placeBid.handle(first); // the same request again
			bid(this.data.user("Ben"), 10_100); // too low
			bid(this.data.user("Cem"), 11_000);

			assertThat(JsonPath.<Integer>read(viewer.next(), "$.amountCents")).isEqualTo(10_000);
			assertThat(JsonPath.<Integer>read(viewer.next(), "$.amountCents")).isEqualTo(11_000);
			assertThat(viewer.unread()).isEmpty();
		}
	}

	@Test
	void aBidThatWasRolledBackIsNeverShown() throws Exception {
		try (var viewer = new LiveViewer(this.port).watch(this.auction)) {
			this.transaction.executeWithoutResult(status -> {
				bid(this.ana, 10_000);
				status.setRollbackOnly();
			});
			bid(this.ana, 12_000);

			assertThat(JsonPath.<Integer>read(viewer.next(), "$.amountCents")).isEqualTo(12_000);
		}
	}

	@Test
	void noBidIsMissingWhenManyPeopleBidAtOnce() throws Exception {
		try (var viewer = new LiveViewer(this.port).watch(this.auction)) {
			var bidders = IntStream.range(0, 50).mapToObj(i -> this.data.user("Bidder " + i)).toList();
			try (var threads = Executors.newVirtualThreadPerTaskExecutor()) {
				for (int i = 0; i < bidders.size(); i++) {
					long bidder = bidders.get(i);
					long amount = 10_000 + i * 500L;
					threads.submit(() -> bid(bidder, amount));
				}
			}

			var saved = this.jdbc.sql("SELECT auction_version FROM bids WHERE auction_id = ?")
				.param(this.auction)
				.query(Integer.class)
				.list();
			var seen = new ArrayList<Integer>();
			while (seen.size() < saved.size()) {
				seen.add(JsonPath.read(viewer.next(), "$.version"));
			}
			assertThat(seen).containsExactlyInAnyOrderElementsOf(saved);
		}
	}

	/** The page loads the auction right after the confirmation, so a bid from then on must arrive as an event. */
	@RepeatedTest(20)
	void nothingIsMissedAfterTheServerHasConfirmed() throws Exception {
		try (var viewer = new LiveViewer(this.port).watch(this.auction)) {
			bid(this.ana, 10_000);

			assertThat(viewer.next()).contains("BidPlaced");
		}
	}

	@Test
	void aBrowserCannotSendAnything() throws Exception {
		try (var viewer = new LiveViewer(this.port).watch(this.auction); var liar = new LiveViewer(this.port)) {
			liar.send("/topic/auctions/" + this.auction, "{\"type\": \"BidPlaced\", \"amountCents\": 1}");
			liar.waitUntilServerDisconnects();
			bid(this.ana, 10_000);

			assertThat(JsonPath.<Integer>read(viewer.next(), "$.amountCents")).isEqualTo(10_000);
		}
	}

	/** The broker understands patterns. Without a check, one subscription could listen to everything. */
	@ParameterizedTest
	@ValueSource(strings = { "/topic/**", "/topic/auctions/*", "/topic/auctions/1/2", "/topic/auctions/", "/queue/1" })
	void aBrowserCanOnlyListenToOneAuctionAtATime(String destination) throws Exception {
		try (var viewer = new LiveViewer(this.port)) {
			viewer.subscribe(destination);

			viewer.waitUntilServerDisconnects();
		}
	}

	@Test
	void anotherWebsiteCannotConnect() {
		assertThatExceptionOfType(ExecutionException.class)
			.isThrownBy(() -> new LiveViewer(this.port, "https://other.example"))
			.withStackTraceContaining("403");
	}

	private BidResult bid(long bidder, long amountCents) {
		return this.placeBid.handle(new PlaceBidCommand(this.auction, bidder, amountCents, UUID.randomUUID()));
	}

	private void close() {
		this.clock.advance(Duration.ofHours(1));
		assertThat(this.closeAuction.handle(new CloseAuctionCommand(this.auction))).isTrue();
	}

}
