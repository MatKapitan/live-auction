package com.liveauction.auction.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.support.TransactionTemplate;

import com.liveauction.IntegrationTest;
import com.liveauction.TestData;

/**
 * Three things to know about JPA before reading the bidding code. Each test is a small experiment:
 * change it, run it, and see what happens. The explanations are in docs/notes/jpa-basics.md.
 */
@IntegrationTest
class JpaBasicsIT {

	private static final Instant NOW = Instant.parse("2027-03-01T17:00:00Z");

	@Autowired
	AuctionRepository auctions;

	/** Runs a block of code in one transaction. @Transactional does the same for a method. */
	@Autowired
	TransactionTemplate transaction;

	@Autowired
	TestData data;

	long auctionId;
	long ana;
	long marko;

	@BeforeEach
	void createAuction() {
		auctionId = data.auction("OPEN", NOW, NOW.plus(Duration.ofHours(1)));
		ana = data.user("Ana");
		marko = data.user("Marko");
	}

	@Test
	void changeIsSavedWithoutCallingSave() {
		transaction.executeWithoutResult(status -> {
			var auction = auctions.findById(auctionId).orElseThrow();
			auction.placeBid(ana, 12_000, NOW);
			// No save() here. Hibernate compares the object with what it loaded and writes the difference.
		});

		var reloaded = auctions.findById(auctionId).orElseThrow();
		assertThat(reloaded.getCurrentPriceCents()).isEqualTo(12_000);
		assertThat(reloaded.getVersion()).isEqualTo(1);
	}

	@Test
	void sameTransactionReturnsTheSameObject() {
		transaction.executeWithoutResult(status -> {
			var first = auctions.findById(auctionId).orElseThrow();
			var second = auctions.findById(auctionId).orElseThrow();
			assertThat(second).isSameAs(first); // the second call did not even ask the database
		});

		var oneTransaction = auctions.findById(auctionId).orElseThrow();
		var anotherTransaction = auctions.findById(auctionId).orElseThrow();
		assertThat(anotherTransaction).isNotSameAs(oneTransaction);
	}

	@Test
	void secondWriterGetsOptimisticLockError() {
		// Ana and Marko both load version 0.
		var anasCopy = auctions.findById(auctionId).orElseThrow();
		var markosCopy = auctions.findById(auctionId).orElseThrow();

		anasCopy.placeBid(ana, 12_000, NOW);
		auctions.save(anasCopy); // the database now has version 1

		markosCopy.placeBid(marko, 11_000, NOW);
		assertThatThrownBy(() -> auctions.save(markosCopy)).isInstanceOf(OptimisticLockingFailureException.class);

		var stored = auctions.findById(auctionId).orElseThrow();
		assertThat(stored.getCurrentBidderId()).isEqualTo(ana);
		assertThat(stored.getCurrentPriceCents()).isEqualTo(12_000);
	}

}
