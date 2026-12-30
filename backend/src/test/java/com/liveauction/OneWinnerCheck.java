package com.liveauction;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reads the result of a bid race from the database and checks that it makes sense. */
@TestComponent
public class OneWinnerCheck {

	private final JdbcClient jdbc;

	OneWinnerCheck(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	record StoredBid(long bidderId, long amountCents, long auctionVersion) {
	}

	record StoredAuction(long currentPriceCents, Long currentBidderId, long version) {
	}

	/** @param accepted how many bidders were told that their bid was accepted */
	public void check(long auctionId, long accepted) {
		var bids = this.jdbc.sql("""
				SELECT bidder_id, amount_cents, auction_version FROM bids
				WHERE auction_id = ? ORDER BY auction_version, id
				""").param(auctionId).query(StoredBid.class).list();
		var step = this.jdbc.sql("SELECT min_increment_cents FROM auctions WHERE id = ?")
			.param(auctionId)
			.query(Long.class)
			.single();
		var auction = this.jdbc.sql("SELECT current_price_cents, current_bidder_id, version FROM auctions WHERE id = ?")
			.param(auctionId)
			.query(StoredAuction.class)
			.single();

		assertThat(accepted).as("somebody must win").isPositive();
		assertThat(bids).as("every accepted bid is saved, and nothing else").hasSize((int) accepted);
		for (int i = 1; i < bids.size(); i++) {
			assertThat(bids.get(i).amountCents()).as("each bid beats the one before it by the minimum step")
				.isGreaterThanOrEqualTo(bids.get(i - 1).amountCents() + step);
			assertThat(bids.get(i).auctionVersion()).as("no two bids were accepted on the same version")
				.isEqualTo(bids.get(i - 1).auctionVersion() + 1);
		}
		assertThat(auction).as("the last accepted bid is the winning one")
			.isEqualTo(new StoredAuction(bids.getLast().amountCents(), bids.getLast().bidderId(), accepted));
	}

}
