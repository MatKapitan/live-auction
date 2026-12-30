package com.liveauction;

import static com.liveauction.user.internal.TestLogin.loggedInAs;
import static com.liveauction.user.internal.TestLogin.withCsrfToken;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.liveauction.auction.CloseAuctionCommand;
import com.liveauction.auction.internal.CloseAuctionHandler;
import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.bidding.internal.PlaceBidHandler;

@IntegrationTest
class AuctionApiIT {

	private static final Duration HOUR = Duration.ofHours(1);

	@Autowired
	MockMvcTester mvc;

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

	Instant now;

	long me;

	@BeforeEach
	void startWithoutAuctions() {
		me = data.user("Me");
		jdbc.sql("TRUNCATE bids, auctions").update();
		now = clock.instant();
	}

	@Test
	void listsAuctionsByStatusWithTheNextToEndFirst() {
		var later = data.auction("OPEN", now, now.plus(HOUR.multipliedBy(2)));
		var sooner = data.auction("OPEN", now, now.plus(HOUR));
		var scheduled = data.auction("SCHEDULED", now.plus(HOUR), now.plus(HOUR.multipliedBy(2)));

		assertThat(get("/api/auctions?status=OPEN")).hasStatusOk()
			.bodyJson()
			.extractingPath("$[*].id")
			.asArray()
			.containsExactly((int) sooner, (int) later);
		assertThat(get("/api/auctions?status=SCHEDULED")).bodyJson()
			.extractingPath("$[*].id")
			.asArray()
			.containsExactly((int) scheduled);
		assertThat(get("/api/auctions?status=NONSENSE")).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void showsEverythingTheAuctionRoomNeeds() {
		var id = data.auction("OPEN", now, now.plus(HOUR));
		var ana = data.user("Ana");
		bid(id, ana, 12_000);

		assertThat(get("/api/auctions/" + id)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{
				  "id": %d, "title": "Old camera", "imageKey": "camera", "sellerName": "Seller", "status": "OPEN",
				  "startPriceCents": 10000, "minIncrementCents": 500, "currentPriceCents": 12000,
				  "minimumNextCents": 12500, "currentBidderId": %d, "currentBidderName": "Ana", "version": 1,
				  "endsAt": "%s", "serverTime": "%s"
				}
				""".formatted(id, ana, now.plus(HOUR), now));
		assertThat(get("/api/auctions/999999999")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void createsAnAuctionThatStartsNow() {
		var response = create("\"Guitar\"", "guitar", 5_000, 100, null, now.plus(HOUR));

		assertThat(response).hasStatus(HttpStatus.CREATED);
		assertThat(response).bodyJson().isLenientlyEqualTo("""
				{"title": "Guitar", "status": "OPEN", "currentPriceCents": 5000, "minimumNextCents": 5000,
				 "currentBidderId": null, "startsAt": "%s"}
				""".formatted(now));
		var seller = jdbc.sql("SELECT seller_id FROM auctions").query(Long.class).single();
		assertThat(seller).isEqualTo(me);
		assertThat(response.getResponse().getHeader("Location")).matches("/api/auctions/\\d+");
	}

	@Test
	void createsAnAuctionThatStartsLater() {
		var response = create("\"Guitar\"", "guitar", 5_000, 100, now.plus(HOUR), now.plus(HOUR.multipliedBy(2)));

		assertThat(response).hasStatus(HttpStatus.CREATED);
		assertThat(response).bodyJson().extractingPath("$.status").isEqualTo("SCHEDULED");
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(textBlock = """
			empty title,            ' ',    guitar,    5000,       100,        ,    60
			unknown picture,        Guitar, spaceship, 5000,       100,        ,    60
			price of zero,          Guitar, guitar,    0,          100,        ,    60
			price above a million,  Guitar, guitar,    100000001,  100,        ,    60
			step of zero,           Guitar, guitar,    5000,       0,          ,    60
			step above a million,   Guitar, guitar,    5000,       100000001,  ,    60
			end now,                Guitar, guitar,    5000,       100,        ,    0
			end before the start,   Guitar, guitar,    5000,       100,        120, 60
			end after 7 days,       Guitar, guitar,    5000,       100,        ,    10081
			""")
	void refusesAnAuctionWithAMistake(String mistake, String title, String image, long price, long step,
			Integer startsInMinutes, int endsInMinutes) {
		var startsAt = startsInMinutes == null ? null : now.plus(Duration.ofMinutes(startsInMinutes));

		var response = create("\"" + title + "\"", image, price, step, startsAt,
				now.plus(Duration.ofMinutes(endsInMinutes)));

		assertThat(response).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(jdbc.sql("SELECT count(*) FROM auctions").query(Long.class).single()).isZero();
	}

	@Test
	void showsTheHistoryNewestFirstInPages() {
		var id = data.auction("OPEN", now, now.plus(HOUR));
		var first = bid(id, data.user("Ana"), 10_000);
		var second = bid(id, data.user("Marko"), 11_000);
		var third = bid(id, data.user("Ivana"), 12_000);

		var newestPage = get("/api/auctions/" + id + "/bids?size=2");
		assertThat(newestPage).hasStatusOk().bodyJson().isLenientlyEqualTo("""
				{"bids": [
				   {"bidId": %d, "bidderName": "Ivana", "amountCents": 12000, "version": 3, "placedAt": "%s"},
				   {"bidId": %d, "bidderName": "Marko", "amountCents": 11000, "version": 2}
				 ], "nextBefore": %d}
				""".formatted(third, now, second, second));

		assertThat(get("/api/auctions/" + id + "/bids?size=2&before=" + second)).bodyJson().isLenientlyEqualTo("""
				{"bids": [{"bidId": %d, "bidderName": "Ana", "amountCents": 10000}], "nextBefore": null}
				""".formatted(first));
	}

	@Test
	void refusesAWrongHistoryRequest() {
		var id = data.auction("OPEN", now, now.plus(HOUR));

		assertThat(get("/api/auctions/" + id + "/bids?size=0")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get("/api/auctions/" + id + "/bids?size=101")).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(get("/api/auctions/999999999/bids")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void showsWhereIAmWinningLosingOrHaveWon() {
		var ana = data.user("Ana");
		var end = now.plus(HOUR);
		var lost = data.auction("OPEN", now, end);
		var won = data.auction("OPEN", now, end);
		var losing = data.auction("OPEN", now, end.plus(HOUR));
		var winning = data.auction("OPEN", now, end.plus(HOUR));
		var notMine = data.auction("OPEN", now, end.plus(HOUR));
		bid(lost, me, 10_000);
		bid(lost, ana, 11_000);
		bid(won, me, 10_000);
		bid(losing, me, 10_000);
		bid(losing, ana, 11_000);
		bid(winning, ana, 10_000);
		bid(winning, me, 13_000);
		bid(notMine, ana, 10_000);
		clock.advance(HOUR);
		closeAuction.handle(new CloseAuctionCommand(lost));
		closeAuction.handle(new CloseAuctionCommand(won));

		assertThat(get("/api/me/bids")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
				[
				  {"auctionId": %d, "title": "Old camera", "imageKey": "camera", "myHighestCents": 13000,
				   "currentPriceCents": 13000, "endsAt": "%s", "result": "WINNING"},
				  {"auctionId": %d, "title": "Old camera", "imageKey": "camera", "myHighestCents": 10000,
				   "currentPriceCents": 11000, "endsAt": "%s", "result": "LOSING"},
				  {"auctionId": %d, "title": "Old camera", "imageKey": "camera", "myHighestCents": 10000,
				   "currentPriceCents": 10000, "endsAt": "%s", "result": "WON"},
				  {"auctionId": %d, "title": "Old camera", "imageKey": "camera", "myHighestCents": 10000,
				   "currentPriceCents": 11000, "endsAt": "%s", "result": "LOST"}
				]
				""".formatted(winning, end.plus(HOUR), losing, end.plus(HOUR), won, end, lost, end));
	}

	private MvcTestResult get(String uri) {
		return mvc.get().uri(uri).with(loggedInAs(me)).exchange();
	}

	private long bid(long auctionId, long bidderId, long amountCents) {
		var result = placeBid.handle(new PlaceBidCommand(auctionId, bidderId, amountCents, UUID.randomUUID()));
		return ((BidResult.Accepted) result).bidId();
	}

	private MvcTestResult create(String titleJson, String imageKey, long startPriceCents, long minIncrementCents,
			Instant startsAt, Instant endsAt) {
		return mvc.post().uri("/api/auctions").contentType(MediaType.APPLICATION_JSON).content("""
				{"title": %s, "imageKey": "%s", "startPriceCents": %d, "minIncrementCents": %d,
				 "startsAt": %s, "endsAt": "%s"}
				""".formatted(titleJson, imageKey, startPriceCents, minIncrementCents,
				startsAt == null ? "null" : "\"" + startsAt + "\"", endsAt))
			.with(loggedInAs(me))
			.with(withCsrfToken())
			.exchange();
	}

}
