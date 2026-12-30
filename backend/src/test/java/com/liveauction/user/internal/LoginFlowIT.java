package com.liveauction.user.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.liveauction.Browser;
import com.liveauction.IntegrationTest;
import com.liveauction.TestClock;
import com.liveauction.TestData;

/** The whole way through the login, over real HTTP with real cookies. */
@IntegrationTest
class LoginFlowIT {

	@LocalServerPort
	int port;

	@Autowired
	JdbcClient jdbc;

	@Autowired
	TestData data;

	@Autowired
	TestClock clock;

	Browser browser;

	@BeforeEach
	void openBrowser() {
		browser = new Browser(port);
	}

	@Test
	void aVisitorBecomesADemoBidderBidsAndLogsOut() {
		assertThat(browser.get("/api/auth/me").statusCode()).as("nobody is logged in").isEqualTo(204);
		var firstToken = browser.cookie("XSRF-TOKEN");
		assertThat(firstToken).isPresent();

		var demo = browser.postJson("/api/auth/demo", "");
		assertThat(demo.statusCode()).isEqualTo(201);
		String username = JsonPath.read(demo.body(), "$.username");
		String password = JsonPath.read(demo.body(), "$.password");

		assertThat(browser.login(username, password).statusCode()).isEqualTo(204);
		assertThat(browser.cookie("XSRF-TOKEN")).as("login brings a new token").isPresent().isNotEqualTo(firstToken);

		var me = browser.get("/api/auth/me");
		assertThat(me.statusCode()).isEqualTo(200);
		int id = JsonPath.read(me.body(), "$.id");
		assertThat(me.body()).isEqualTo("{\"id\":%d,\"displayName\":\"Demo bidder %d\",\"role\":\"DEMO\"}".formatted(id, id));
		assertThat(bid()).isEqualTo(201);

		assertThat(browser.postJson("/api/auth/logout", "").statusCode()).isEqualTo(204);
		assertThat(browser.cookie("XSRF-TOKEN")).as("logout removes the token").isEmpty();
		assertThat(browser.postJson("/api/auth/demo", "").statusCode()).as("no token, no POST").isEqualTo(403);

		assertThat(browser.get("/api/auth/me").statusCode()).as("logged out").isEqualTo(204);
		assertThat(bid()).as("a token alone is not a login").isEqualTo(401);
		assertThat(browser.postJson("/api/auth/demo", "").statusCode()).as("the new token works").isEqualTo(201);
	}

	@Test
	void aWrongPasswordIsRefused() {
		browser.get("/api/auth/me");
		var demo = browser.postJson("/api/auth/demo", "").body();

		assertThat(browser.login(JsonPath.read(demo, "$.username"), "wrong").statusCode()).isEqualTo(401);
		assertThat(browser.login("nobody@example.test", "wrong").statusCode()).isEqualTo(401);
	}

	/** Otherwise the browser would show "wrong password" when only the token was missing. */
	@Test
	void aLoginWithoutACsrfTokenIsForbiddenAndNotUnauthorized() {
		assertThat(browser.login("nobody@example.test", "wrong").statusCode()).isEqualTo(403);
	}

	@Test
	void theSessionCookieIsHiddenFromJavaScript() {
		browser.get("/api/auth/me");
		var demo = browser.postJson("/api/auth/demo", "").body();

		var login = browser.login(JsonPath.read(demo, "$.username"), JsonPath.read(demo, "$.password"));

		assertThat(login.headers().allValues("Set-Cookie"))
			.anySatisfy(cookie -> assertThat(cookie).contains("SESSION").contains("HttpOnly").contains("SameSite=Lax"));
	}

	/** A session for every anonymous request would let anybody fill the database. */
	@Test
	void visitorsWithoutLoginGetNoSession() {
		assertThat(browser.get("/api/me/bids").statusCode()).isEqualTo(401);
		browser.get("/api/auctions");

		assertThat(browser.cookie("SESSION")).isEmpty();
		assertThat(browser.cookie("JSESSIONID")).isEmpty();
	}

	@Test
	void passwordsAreStoredHashed() {
		browser.get("/api/auth/me");
		var demo = browser.postJson("/api/auth/demo", "").body();

		var stored = jdbc.sql("SELECT password_hash FROM users WHERE email = ?")
			.param(JsonPath.<String>read(demo, "$.username"))
			.query(String.class)
			.single();

		assertThat(stored).startsWith("{bcrypt}").doesNotContain(JsonPath.<String>read(demo, "$.password"));
	}

	private int bid() {
		var auctionId = data.auction("OPEN", clock.instant(), clock.instant().plus(Duration.ofHours(1)));
		return browser
			.postJson("/api/auctions/" + auctionId + "/bids",
					"{\"amountCents\": 10000, \"clientBidId\": \"" + UUID.randomUUID() + "\"}")
			.statusCode();
	}

}
