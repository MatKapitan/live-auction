package com.liveauction.user.internal;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;

import com.liveauction.BackendApplication;
import com.liveauction.Browser;
import com.liveauction.IntegrationTest;

/** Starts a second copy of the app on the same database, as after a restart or behind a load balancer. */
@IntegrationTest
class SessionIT {

	@LocalServerPort
	int port;

	@Autowired
	Environment environment;

	@Test
	void aLoginWorksInEveryCopyOfTheApp() {
		var browser = new Browser(port).enterAsDemoBidder();
		var me = browser.get("/api/auth/me").body();

		try (var secondCopy = new SpringApplicationBuilder(BackendApplication.class).run("--server.port=0",
				"--app.scheduling.enabled=false", "--spring.docker.compose.enabled=false",
				"--spring.datasource.url=" + environment.getProperty("spring.datasource.url"),
				"--spring.datasource.username=" + environment.getProperty("spring.datasource.username"),
				"--spring.datasource.password=" + environment.getProperty("spring.datasource.password"))) {
			var secondPort = secondCopy.getEnvironment().getRequiredProperty("local.server.port", Integer.class);
			var sameUser = browser.sameUserOn(secondPort);

			assertThat(sameUser.get("/api/auth/me").body()).contains("Demo bidder").isEqualTo(me);

			browser.postJson("/api/auth/logout", "");
			assertThat(sameUser.get("/api/auth/me").statusCode()).as("logout works everywhere at once").isEqualTo(204);
		}
	}

}
