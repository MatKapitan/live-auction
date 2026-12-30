package com.liveauction.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deletes everything that visitors left on the public demo. It is off by default, so nobody loses
 * their local data. It is the only class that knows the tables of all modules: together, they can be
 * emptied in one short transaction.
 */
@Component
@ConditionalOnBooleanProperty("app.demo.nightly-reset")
class NightlyReset {

	private static final Logger log = LoggerFactory.getLogger(NightlyReset.class);

	private final JdbcClient jdbc;

	private final DemoAuctionsJob demoAuctions;

	NightlyReset(JdbcClient jdbc, DemoAuctionsJob demoAuctions) {
		this.jdbc = jdbc;
		this.demoAuctions = demoAuctions;
	}

	/**
	 * Locks bids before auctions, in the same order as a bid does. The other order could make the two
	 * wait for each other. Ids go on counting, so an old link never leads to another auction.
	 */
	@Scheduled(cron = "0 0 3 * * *", zone = "UTC")
	@Transactional
	public void run() {
		this.jdbc.sql("TRUNCATE bids, auctions, spring_session, spring_session_attributes").update();
		var visitors = this.jdbc.sql("DELETE FROM users WHERE role = 'DEMO'").update();
		this.demoAuctions.run();
		log.info("Nightly reset: removed {} demo users and all auctions", visitors);
	}

}
