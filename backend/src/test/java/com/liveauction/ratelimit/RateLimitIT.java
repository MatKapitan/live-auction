package com.liveauction.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.UUID;
import java.util.function.IntSupplier;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;

import com.liveauction.Browser;
import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;

/** The clock of the tests stands still, so nothing is allowed again until a test moves it. */
@IntegrationTest
class RateLimitIT {

	@LocalServerPort
	int port;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	String bids;

	@BeforeEach
	void createAuction() {
		bids = "/api/auctions/%d/bids"
			.formatted(data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1))));
	}

	@Test
	void aUserMayBidTenTimesAtOnceAndThenOncePerSecond() {
		var ana = new Browser(port).enterAsDemoBidder();
		assertThat(countUntilRefused(() -> tooLowBid(ana))).isEqualTo(10);

		var refused = ana.postJson(bids, tooLow());
		assertThat(refused.statusCode()).isEqualTo(429);
		assertThat(refused.headers().firstValue("Retry-After")).contains("1");
		assertThat(refused.body()).contains("Too many requests");

		clock.advance(Duration.ofSeconds(1));
		assertThat(tooLowBid(ana)).isEqualTo(409);
		assertThat(tooLowBid(ana)).isEqualTo(429);
	}

	@Test
	void usersBehindTheSameAddressDoNotShareTheLimitForBids() {
		var ana = new Browser(port, "203.0.113.1").enterAsDemoBidder();
		var marko = new Browser(port, "203.0.113.1").enterAsDemoBidder();
		countUntilRefused(() -> tooLowBid(ana));

		assertThat(tooLowBid(marko)).isEqualTo(409);
	}

	@Test
	void anAddressMayCreateTenDemoUsersAtOnce() {
		var visitor = new Browser(port, "203.0.113.2");
		visitor.get("/api/auth/me");

		assertThat(countUntilRefused(() -> visitor.postJson("/api/auth/demo", "").statusCode())).isEqualTo(10);

		var other = new Browser(port, "203.0.113.3");
		other.get("/api/auth/me");
		assertThat(other.postJson("/api/auth/demo", "").statusCode()).isEqualTo(201);
	}

	@Test
	void anAddressMayTryTwentyLogins() {
		var visitor = new Browser(port, "203.0.113.4");
		visitor.get("/api/auth/me");

		assertThat(countUntilRefused(() -> visitor.login("ana@example.test", "wrong").statusCode())).isEqualTo(20);
	}

	@Test
	void anAddressMayStartFiveAuctionsEvenWithSeveralUsers() {
		var ana = new Browser(port, "203.0.113.5").enterAsDemoBidder();
		var marko = new Browser(port, "203.0.113.5").enterAsDemoBidder();

		assertThat(countUntilRefused(() -> newAuction(ana))).isEqualTo(5);
		assertThat(newAuction(marko)).isEqualTo(429);
	}

	@Test
	void lookingIsNeverLimited() {
		var visitor = new Browser(port);

		for (int i = 0; i < 100; i++) {
			assertThat(visitor.get("/api/auctions").statusCode()).isEqualTo(200);
		}
	}

	/** Spring decodes %6F before it looks for the controller, so the limit must do the same. */
	@Test
	void anotherSpellingOfTheAddressDoesNotHelp() throws Exception {
		var visitor = new Browser(port, "203.0.113.6");
		visitor.get("/api/auth/me");
		countUntilRefused(() -> visitor.postJson("/api/auth/demo", "").statusCode());

		assertThat(visitor.postJson("/api/auth/dem%6F", "").statusCode()).isEqualTo(429);
	}

	/** Caddy adds the real address at the end. Whatever the visitor wrote before it must not count. */
	@Test
	void aVisitorCannotInventAnAddress() throws Exception {
		var token = UUID.randomUUID().toString();
		try (var http = HttpClient.newHttpClient()) {
			var fakeAddress = new int[1];
			assertThat(countUntilRefused(() -> {
				var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/demo"))
					.header("X-Forwarded-For", "192.0.2.%d, 203.0.113.7".formatted(++fakeAddress[0]))
					.header("Cookie", "XSRF-TOKEN=" + token)
					.header("X-XSRF-TOKEN", token)
					.POST(BodyPublishers.noBody())
					.build();
				return http.sendAsync(request, BodyHandlers.discarding()).join().statusCode();
			})).isEqualTo(10);
		}
	}

	private int tooLowBid(Browser browser) {
		return browser.postJson(bids, tooLow()).statusCode();
	}

	private static String tooLow() {
		return "{\"amountCents\": 1, \"clientBidId\": \"%s\"}".formatted(UUID.randomUUID());
	}

	private int newAuction(Browser browser) {
		return browser.postJson("/api/auctions", """
				{"title": "Lamp", "imageKey": "lamp", "startPriceCents": 100, "minIncrementCents": 100, "endsAt": "%s"}
				""".formatted(clock.instant().plus(Duration.ofHours(1)))).statusCode();
	}

	/** Sends the same request again and again, and counts how many are answered before the first 429. */
	private static int countUntilRefused(IntSupplier request) {
		for (int answered = 0; answered < 50; answered++) {
			if (request.getAsInt() == 429) {
				return answered;
			}
		}
		throw new AssertionError("There is no limit");
	}

}
