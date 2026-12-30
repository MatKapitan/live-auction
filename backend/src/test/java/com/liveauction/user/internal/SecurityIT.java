package com.liveauction.user.internal;

import static com.liveauction.user.internal.TestLogin.loggedInAs;
import static com.liveauction.user.internal.TestLogin.withCsrfToken;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;

import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;

/** The five security cases of the project plan. */
@IntegrationTest
class SecurityIT {

	@Autowired
	MockMvcTester mvc;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	long auctionId;

	long ana;

	@BeforeEach
	void createAuction() {
		auctionId = data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));
		ana = data.user("Ana");
	}

	@Test
	void anybodyMayReadAnAuction() {
		assertThat(mvc.get().uri("/api/auctions/{id}", auctionId)).hasStatusOk();
		assertThat(mvc.get().uri("/api/auctions/{id}/bids", auctionId)).hasStatusOk();
	}

	@Test
	void aBidWithoutLoginIsRefused() {
		assertThat(bid("").with(withCsrfToken())).hasStatus(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void aBidWithoutACsrfTokenIsRefused() {
		assertThat(bid("").with(loggedInAs(ana))).hasStatus(HttpStatus.FORBIDDEN);
	}

	@Test
	void aBidWithLoginAndCsrfTokenIsAccepted() {
		assertThat(bid("").with(loggedInAs(ana)).with(withCsrfToken())).hasStatus(HttpStatus.CREATED);
	}

	@Test
	void nobodyCanBidAsSomebodyElse() {
		var marko = data.user("Marko");
		var somebodyElse = ", \"bidderId\": %1$d, \"userId\": %1$d".formatted(marko);

		assertThat(bid(somebodyElse).with(loggedInAs(ana)).with(withCsrfToken())).hasStatus(HttpStatus.CREATED);

		var bidder = jdbc.sql("SELECT bidder_id FROM bids WHERE auction_id = ?")
			.param(auctionId)
			.query(Long.class)
			.single();
		assertThat(bidder).isEqualTo(ana);
	}

	private MockMvcRequestBuilder bid(String moreJson) {
		return mvc.post()
			.uri("/api/auctions/{id}/bids", auctionId)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"amountCents\": 10000, \"clientBidId\": \"" + UUID.randomUUID() + "\"" + moreJson + "}");
	}

}
