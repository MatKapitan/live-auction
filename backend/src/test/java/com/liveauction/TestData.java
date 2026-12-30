package com.liveauction;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Creates rows directly in the database, without using the code that is being tested. */
@TestComponent
public class TestData {

	private final JdbcClient jdbc;

	TestData(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public long user(String name) {
		return this.jdbc.sql("""
				INSERT INTO users (email, display_name, password_hash, role)
				VALUES (:email, :name, 'not-a-real-hash', 'USER') RETURNING id
				""")
			.param("email", UUID.randomUUID() + "@example.test")
			.param("name", name)
			.query(Long.class)
			.single();
	}

	/** Starts at €100.00, minimum step €5.00. */
	public long auction(String status, Instant startsAt, Instant endsAt) {
		return this.jdbc.sql("""
				INSERT INTO auctions (seller_id, title, image_key, start_price_cents, min_increment_cents,
				                      current_price_cents, status, starts_at, ends_at)
				VALUES (:seller, 'Old camera', 'camera', 10000, 500, 10000, :status, :startsAt, :endsAt)
				RETURNING id
				""")
			.param("seller", user("Seller"))
			.param("status", status)
			.param("startsAt", startsAt.atOffset(ZoneOffset.UTC))
			.param("endsAt", endsAt.atOffset(ZoneOffset.UTC))
			.query(Long.class)
			.single();
	}

}
