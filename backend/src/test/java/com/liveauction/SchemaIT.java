package com.liveauction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** The database itself must refuse wrong data, even if the application has a bug. */
@SpringBootTest
@Import(PostgresTestConfig.class)
@Transactional
class SchemaIT {

	private static final OffsetDateTime START = OffsetDateTime.parse("2027-03-01T17:00:00Z");

	@Autowired
	JdbcClient jdbc;

	@Test
	void createsTheCoreTables() {
		var tables = jdbc.sql("""
				SELECT table_name FROM information_schema.tables
				WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
				""").query(String.class).list();

		assertThat(tables).contains("users", "auctions", "bids");
	}

	@Test
	void refusesASecondBidWithTheSameClientBidId() {
		long bidder = insertUser();
		long auction = insertAuction("OPEN", 500, START.plusHours(1));
		var clientBidId = UUID.randomUUID();
		insertBid(auction, bidder, clientBidId);

		assertThatThrownBy(() -> insertBid(auction, bidder, clientBidId))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("bids_bidder_client_bid_id_key");
	}

	@Test
	void refusesAnAuctionThatEndsWhenItStarts() {
		assertThatThrownBy(() -> insertAuction("OPEN", 500, START))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("auctions_ends_after_start");
	}

	@Test
	void refusesAnUnknownStatus() {
		assertThatThrownBy(() -> insertAuction("PAUSED", 500, START.plusHours(1)))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("auctions_status_known");
	}

	@Test
	void refusesAMinimumStepOfZero() {
		assertThatThrownBy(() -> insertAuction("OPEN", 0, START.plusHours(1)))
			.isInstanceOf(DataIntegrityViolationException.class)
			.hasMessageContaining("auctions_increment_positive");
	}

	private long insertUser() {
		return jdbc.sql("""
				INSERT INTO users (email, display_name, password_hash, role)
				VALUES (:email, 'Test user', 'not-a-real-hash', 'USER') RETURNING id
				""").param("email", UUID.randomUUID() + "@example.test").query(Long.class).single();
	}

	private long insertAuction(String status, long incrementCents, OffsetDateTime endsAt) {
		return jdbc.sql("""
				INSERT INTO auctions (seller_id, title, image_key, start_price_cents, min_increment_cents,
				                      current_price_cents, status, starts_at, ends_at)
				VALUES (:seller, 'Old camera', 'camera', 10000, :increment, 10000, :status, :startsAt, :endsAt)
				RETURNING id
				""")
			.param("seller", insertUser())
			.param("increment", incrementCents)
			.param("status", status)
			.param("startsAt", START)
			.param("endsAt", endsAt)
			.query(Long.class)
			.single();
	}

	private void insertBid(long auctionId, long bidderId, UUID clientBidId) {
		jdbc.sql("""
				INSERT INTO bids (auction_id, bidder_id, amount_cents, client_bid_id, placed_at)
				VALUES (:auction, :bidder, 10500, :clientBidId, :placedAt)
				""")
			.param("auction", auctionId)
			.param("bidder", bidderId)
			.param("clientBidId", clientBidId)
			.param("placedAt", START.plusMinutes(1))
			.update();
	}

}
