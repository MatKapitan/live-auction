package com.liveauction.demo;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.auction.AuctionService;
import com.liveauction.auction.AuctionView;
import com.liveauction.auction.CreateAuctionCommand;
import com.liveauction.user.UserService;

/** Keeps four auctions of our own open, so a visitor never finds an empty site. */
@Component
class DemoAuctionsJob {

	private static final int ALWAYS_OPEN = 4;

	/** Any number, as long as nobody else in this database uses it. */
	private static final long LOCK = 20261230;

	private record Lot(String title, String imageKey, long startPriceCents, long minIncrementCents, int minutes) {
	}

	/** Every lot has another length, so there is always one that ends soon and one with enough time. */
	private static final List<Lot> LOTS = List.of(
			new Lot("Desk lamp with a long arm", "lamp", 15_00, 1_00, 6),
			new Lot("Film camera from the 1970s", "camera", 60_00, 5_00, 12),
			new Lot("Typewriter that still smells of ink", "typewriter", 50_00, 5_00, 15),
			new Lot("City bicycle, freshly painted", "bicycle", 80_00, 5_00, 20),
			new Lot("Wristwatch with a leather strap", "watch", 90_00, 5_00, 25),
			new Lot("Acoustic guitar with new strings", "guitar", 120_00, 10_00, 30),
			new Lot("Blue vase without a crack", "vase", 25_00, 2_00, 45),
			new Lot("Mountain lake, oil on canvas", "painting", 300_00, 25_00, 60));

	private final AuctionService auctions;

	private final UserService users;

	private final JdbcClient jdbc;

	private final Clock clock;

	DemoAuctionsJob(AuctionService auctions, UserService users, JdbcClient jdbc, Clock clock) {
		this.auctions = auctions;
		this.users = users;
		this.jdbc = jdbc;
		this.clock = clock;
	}

	/** Auctions of visitors do not count. Otherwise four bad ones could push ours away. */
	@Scheduled(fixedDelay = 5000)
	@Transactional
	public void run() {
		if (!onlyCopyWorkingOnThis()) {
			return;
		}
		var seller = this.users.auctionHouseId();
		var openTitles = this.auctions.openAuctionsOf(seller)
			.stream()
			.map(AuctionView::title)
			.collect(Collectors.toSet());

		var free = new ArrayList<>(LOTS);
		free.removeIf(lot -> openTitles.contains(lot.title()));
		Collections.shuffle(free);
		free.stream().limit(Math.max(0, ALWAYS_OPEN - openTitles.size())).forEach(lot -> open(lot, seller));
	}

	private void open(Lot lot, long seller) {
		this.auctions.create(new CreateAuctionCommand(seller, lot.title(), lot.imageKey(), lot.startPriceCents(),
				lot.minIncrementCents(), null, this.clock.instant().plus(Duration.ofMinutes(lot.minutes()))));
	}

	/** Asks PostgreSQL for a lock that belongs to no table. It is free again when the transaction ends. */
	private boolean onlyCopyWorkingOnThis() {
		return this.jdbc.sql("SELECT pg_try_advisory_xact_lock(:lock)")
			.param("lock", LOCK)
			.query(Boolean.class)
			.single();
	}

}
