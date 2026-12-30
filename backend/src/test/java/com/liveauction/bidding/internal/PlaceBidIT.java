package com.liveauction.bidding.internal;

import static com.liveauction.user.internal.TestLogin.loggedInAs;
import static com.liveauction.user.internal.TestLogin.withCsrfToken;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;
import com.liveauction.auction.AuctionService;
import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.user.UserService;

@IntegrationTest
class PlaceBidIT {

	@Autowired
	MockMvcTester mvc;

	@Autowired
	PlaceBidHandler handler;

	@Autowired
	AuctionService auctions;

	@Autowired
	BidRepository bids;

	@Autowired
	UserService users;

	@Autowired
	ApplicationEventPublisher events;

	@Autowired
	TransactionTemplate transaction;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	long auctionId;

	long me;

	@BeforeEach
	void createAuction() {
		auctionId = openAuction();
		me = data.user("Me");
	}

	@Test
	void anAcceptedBidChangesPriceBidderAndVersionTogether() {
		var response = bid(auctionId, "10000", UUID.randomUUID());

		assertThat(response).hasStatus(HttpStatus.CREATED);
		assertThat(response).bodyJson().extractingPath("$.auctionId").asNumber().isEqualTo((int) auctionId);
		assertThat(response).bodyJson().extractingPath("$.amountCents").asNumber().isEqualTo(10_000);
		assertThat(response).bodyJson().extractingPath("$.version").asNumber().isEqualTo(1);
		assertThat(response).bodyJson().extractingPath("$.bidId").asNumber().isNotNull();

		var auction = jdbc.sql("SELECT current_price_cents, current_bidder_id, version FROM auctions WHERE id = ?")
			.param(auctionId)
			.query()
			.singleRow();
		assertThat(auction).containsEntry("current_price_cents", 10_000L)
			.containsEntry("current_bidder_id", me)
			.containsEntry("version", 1L);
		assertThat(bidCount()).isEqualTo(1);
	}

	@Test
	void aRejectedBidSaysWhyAndWhatTheMinimumIs() {
		handler.handle(new PlaceBidCommand(auctionId, data.user("Ana"), 10_000, UUID.randomUUID()));

		var response = bid(auctionId, "10499", UUID.randomUUID());

		assertThat(response).hasStatus(HttpStatus.CONFLICT);
		assertThat(response).bodyJson()
			.isLenientlyEqualTo("""
					{"reason": "BELOW_MINIMUM", "minimumNextCents": 10500}
					""");
		assertThat(bidCount()).isEqualTo(1);
	}

	@Test
	void aRepeatedRequestGetsTheFirstAnswerEvenAfterSomebodyElseBidMore() throws Exception {
		var clientBidId = UUID.randomUUID();
		var first = bid(auctionId, "10000", clientBidId);
		handler.handle(new PlaceBidCommand(auctionId, data.user("Ana"), 20_000, UUID.randomUUID()));

		var second = bid(auctionId, "10000", clientBidId);

		assertThat(second).hasStatus(HttpStatus.CREATED);
		assertThat(second.getResponse().getContentAsString()).isEqualTo(first.getResponse().getContentAsString());
		assertThat(bidCount()).isEqualTo(2);
	}

	@RepeatedTest(20)
	void theSameRequestSentTenTimesAtOnceIsOneBidWithOneAnswer() throws Exception {
		var command = new PlaceBidCommand(auctionId, data.user("Ana"), 10_000, UUID.randomUUID());

		var answers = allAtOnce(10, () -> handler.handle(command));

		assertThat(answers).hasOnlyElementsOfType(BidResult.Accepted.class);
		assertThat(answers.stream().distinct()).hasSize(1);
		assertThat(bidCount()).isEqualTo(1);
	}

	/**
	 * The test above almost never hits the worst moment, so this one forces it: the twin request
	 * commits after this request looked for an earlier bid and before it reads the auction.
	 */
	@Test
	void aTwinRequestThatCommitsFirstDoesNotTurnTheAnswerIntoARejection() {
		var command = new PlaceBidCommand(auctionId, data.user("Ana"), 10_000, UUID.randomUUID());
		var twinsAnswer = new AtomicReference<BidResult>();
		var auctionsAfterTheTwin = mock(AuctionService.class, call -> {
			twinsAnswer.set(CompletableFuture.supplyAsync(() -> handler.handle(command)).join());
			return call.getMethod().invoke(auctions, call.getArguments());
		});
		var slowHandler = new PlaceBidHandler(auctionsAfterTheTwin, bids, users, events, clock);

		var answer = transaction.execute(status -> slowHandler.handle(command));

		assertThat(answer).isInstanceOf(BidResult.Accepted.class).isEqualTo(twinsAnswer.get());
		assertThat(bidCount()).isEqualTo(1);
	}

	@Test
	void theSameClientBidIdCannotBeUsedForADifferentBid() {
		var clientBidId = UUID.randomUUID();
		bid(auctionId, "10000", clientBidId);

		assertThat(bid(auctionId, "11000", clientBidId)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
		assertThat(bid(openAuction(), "10000", clientBidId)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
	}

	@ParameterizedTest
	@ValueSource(strings = { "0", "-1", "100000001", "99999999999999999999", "null", "\"abc\"" })
	void refusesAmountsThatMakeNoSense(String amount) {
		assertThat(bid(auctionId, amount, UUID.randomUUID())).hasStatus(HttpStatus.BAD_REQUEST);
		assertThat(bidCount()).isZero();
	}

	@Test
	void refusesABidWithoutAClientBidId() {
		assertThat(bid(auctionId, "10000", null)).hasStatus(HttpStatus.BAD_REQUEST);
	}

	@Test
	void anUnknownAuctionIsNotFound() {
		assertThat(bid(999_999_999, "10000", UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
	}

	private MvcTestResult bid(long auction, String amountCents, UUID clientBidId) {
		var id = clientBidId == null ? "null" : "\"" + clientBidId + "\"";
		return mvc.post()
			.uri("/api/auctions/{id}/bids", auction)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"amountCents\": " + amountCents + ", \"clientBidId\": " + id + "}")
			.with(loggedInAs(me))
			.with(withCsrfToken())
			.exchange();
	}

	private long openAuction() {
		return data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));
	}

	private long bidCount() {
		return jdbc.sql("SELECT count(*) FROM bids WHERE auction_id = ?").param(auctionId).query(Long.class).single();
	}

	private static <T> List<T> allAtOnce(int threads, Callable<T> task) throws Exception {
		var start = new CountDownLatch(1);
		try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
			var futures = new ArrayList<Future<T>>();
			for (int i = 0; i < threads; i++) {
				futures.add(executor.submit(() -> {
					start.await();
					return task.call();
				}));
			}
			start.countDown();
			var results = new ArrayList<T>();
			for (var future : futures) {
				results.add(future.get());
			}
			return results;
		}
	}

}
