package com.liveauction.auction.internal;

import static com.liveauction.auction.RejectReason.ABOVE_MAXIMUM;
import static com.liveauction.auction.RejectReason.ALREADY_LEADING;
import static com.liveauction.auction.RejectReason.AUCTION_CLOSED;
import static com.liveauction.auction.RejectReason.BELOW_MINIMUM;
import static com.liveauction.auction.RejectReason.NOT_STARTED;
import static com.liveauction.auction.RejectReason.OWN_AUCTION;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.liveauction.auction.AuctionStatus;

class AuctionTest {

	private static final Instant START = Instant.parse("2027-03-01T17:00:00Z");
	private static final Instant END = START.plus(Duration.ofHours(1));
	private static final Instant DURING = START.plus(Duration.ofMinutes(10));

	private static final long SELLER = 1;
	private static final long ANA = 2;
	private static final long MARKO = 3;

	/** Starts at €100.00, minimum step €5.00. */
	private final Auction auction = createdAt(START);

	@Test
	void firstBidMayBeExactlyTheStartPrice() {
		assertThat(auction.minimumNextCents()).isEqualTo(10_000);
		assertThat(auction.placeBid(ANA, 10_000, DURING)).isEmpty();

		assertThat(auction.getCurrentPriceCents()).isEqualTo(10_000);
		assertThat(auction.getCurrentBidderId()).isEqualTo(ANA);
	}

	@Test
	void nextBidMustAddTheMinimumStep() {
		auction.placeBid(ANA, 10_000, DURING);

		assertThat(auction.minimumNextCents()).isEqualTo(10_500);
		assertThat(auction.placeBid(MARKO, 10_499, DURING)).contains(BELOW_MINIMUM);
		assertThat(auction.placeBid(MARKO, 10_500, DURING)).isEmpty();
	}

	@Test
	void rejectsAFirstBidBelowTheStartPrice() {
		assertThat(auction.placeBid(ANA, 9_999, DURING)).contains(BELOW_MINIMUM);
	}

	/** Otherwise one visitor could jump to the highest possible bid, and nobody could ever answer. */
	@Test
	void rejectsABidMoreThanAThousandStepsAboveTheLowestValidBid() {
		assertThat(auction.maximumNextCents()).isEqualTo(10_000 + 1000 * 500);
		assertThat(auction.placeBid(ANA, 510_001, DURING)).contains(ABOVE_MAXIMUM);
		assertThat(auction.placeBid(ANA, 510_000, DURING)).isEmpty();

		assertThat(auction.maximumNextCents()).isEqualTo(510_500 + 1000 * 500);
	}

	@Test
	void noBidCanBeHigherThanAMillionEuros() {
		var expensive = new Auction(SELLER, "Island", "painting", 90_000_000, 1_000_000, START, END, DURING);

		assertThat(expensive.maximumNextCents()).isEqualTo(100_000_000);
	}

	@Test
	void rejectsABidBeforeTheStart() {
		var scheduled = createdAt(START.minusSeconds(60));

		assertThat(scheduled.getStatus()).isEqualTo(AuctionStatus.SCHEDULED);
		assertThat(scheduled.placeBid(ANA, 10_000, START.minusSeconds(1))).contains(NOT_STARTED);
	}

	@Test
	void rejectsABidAtTheExactEndTimeEvenIfTheAuctionIsNotClosedYet() {
		assertThat(auction.getStatus()).isEqualTo(AuctionStatus.OPEN);
		assertThat(auction.placeBid(ANA, 10_000, END)).contains(AUCTION_CLOSED);
	}

	@Test
	void acceptsABidJustBeforeTheEnd() {
		assertThat(auction.placeBid(ANA, 10_000, END.minusMillis(1))).isEmpty();
	}

	@Test
	void rejectsABidOnAClosedAuction() {
		auction.close(END);

		// Even with a clock that runs behind, closed stays closed.
		assertThat(auction.placeBid(ANA, 10_000, DURING)).contains(AUCTION_CLOSED);
	}

	@Test
	void rejectsTheSellersOwnBid() {
		assertThat(auction.placeBid(SELLER, 10_000, DURING)).contains(OWN_AUCTION);
	}

	@Test
	void rejectsASecondBidFromTheLeader() {
		auction.placeBid(ANA, 10_000, DURING);

		assertThat(auction.placeBid(ANA, 20_000, DURING)).contains(ALREADY_LEADING);
	}

	@Test
	void aRejectedBidChangesNothing() {
		auction.placeBid(ANA, 10_000, DURING);
		auction.placeBid(MARKO, 10_001, DURING);

		assertThat(auction.getCurrentPriceCents()).isEqualTo(10_000);
		assertThat(auction.getCurrentBidderId()).isEqualTo(ANA);
	}

	@Test
	void opensAScheduledAuctionOnlyWhenItIsDue() {
		var scheduled = createdAt(START.minusSeconds(60));

		assertThatIllegalStateException().isThrownBy(() -> scheduled.open(START.minusSeconds(1)));
		scheduled.open(START);

		assertThat(scheduled.getStatus()).isEqualTo(AuctionStatus.OPEN);
		assertThat(scheduled.placeBid(ANA, 10_000, START)).isEmpty();
	}

	@Test
	void doesNotCloseBeforeTheEnd() {
		assertThatIllegalStateException().isThrownBy(() -> auction.close(END.minusMillis(1)));
	}

	@Test
	void aClosedAuctionNeverChangesAgain() {
		auction.close(END);

		assertThat(auction.getStatus()).isEqualTo(AuctionStatus.CLOSED);
		assertThatIllegalStateException().isThrownBy(() -> auction.open(END));
		assertThatIllegalStateException().isThrownBy(() -> auction.close(END));
	}

	private static Auction createdAt(Instant now) {
		return new Auction(SELLER, "Old camera", "camera", 10_000, 500, START, END, now);
	}

}
