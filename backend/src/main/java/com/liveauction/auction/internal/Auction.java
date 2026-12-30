package com.liveauction.auction.internal;

import java.time.Instant;
import java.util.Optional;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import com.liveauction.auction.AuctionStatus;
import com.liveauction.auction.RejectReason;

/** One auction and its rules. The rules are plain Java and never touch the database. */
@Entity
@Table(name = "auctions")
public class Auction {

	private static final long MOST_STEPS_AT_ONCE = 1000;

	/** One million euros. */
	private static final long HIGHEST_BID_CENTS = 100_000_000;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private long sellerId;

	private String title;

	private String imageKey;

	private long startPriceCents;

	private long minIncrementCents;

	private long currentPriceCents;

	private Long currentBidderId;

	@Enumerated(EnumType.STRING)
	private AuctionStatus status;

	private Instant startsAt;

	private Instant endsAt;

	/**
	 * The optimistic lock. Every UPDATE becomes "... SET version = 6 WHERE id = ? AND version = 5".
	 * If another transaction was faster, no row matches and Hibernate throws an exception.
	 */
	@Version
	private long version;

	/** For Hibernate only. */
	protected Auction() {
	}

	public Auction(long sellerId, String title, String imageKey, long startPriceCents, long minIncrementCents,
			Instant startsAt, Instant endsAt, Instant now) {
		this.sellerId = sellerId;
		this.title = title;
		this.imageKey = imageKey;
		this.startPriceCents = startPriceCents;
		this.minIncrementCents = minIncrementCents;
		this.currentPriceCents = startPriceCents;
		this.startsAt = startsAt;
		this.endsAt = endsAt;
		this.status = now.isBefore(startsAt) ? AuctionStatus.SCHEDULED : AuctionStatus.OPEN;
	}

	/**
	 * Applies the bid if every rule allows it.
	 * @return why the bid was refused, or empty if it was accepted
	 */
	public Optional<RejectReason> placeBid(long bidderId, long amountCents, Instant now) {
		var reason = reasonToReject(bidderId, amountCents, now);
		if (reason.isEmpty()) {
			this.currentPriceCents = amountCents;
			this.currentBidderId = bidderId;
		}
		return reason;
	}

	private Optional<RejectReason> reasonToReject(long bidderId, long amountCents, Instant now) {
		if (this.status == AuctionStatus.SCHEDULED) {
			return Optional.of(RejectReason.NOT_STARTED);
		}
		// The job that closes auctions runs every second. The end time counts even before it runs.
		if (this.status == AuctionStatus.CLOSED || !now.isBefore(this.endsAt)) {
			return Optional.of(RejectReason.AUCTION_CLOSED);
		}
		if (bidderId == this.sellerId) {
			return Optional.of(RejectReason.OWN_AUCTION);
		}
		if (this.currentBidderId != null && bidderId == this.currentBidderId) {
			return Optional.of(RejectReason.ALREADY_LEADING);
		}
		if (amountCents < minimumNextCents()) {
			return Optional.of(RejectReason.BELOW_MINIMUM);
		}
		if (amountCents > maximumNextCents()) {
			return Optional.of(RejectReason.ABOVE_MAXIMUM);
		}
		return Optional.empty();
	}

	/** The lowest amount that the next bid must have. */
	public long minimumNextCents() {
		return this.currentBidderId == null ? this.startPriceCents : this.currentPriceCents + this.minIncrementCents;
	}

	/**
	 * The highest amount that the next bid may have. It catches typing mistakes, and nobody can jump to
	 * a price that no other bid could ever beat.
	 */
	public long maximumNextCents() {
		return Math.min(minimumNextCents() + MOST_STEPS_AT_ONCE * this.minIncrementCents, HIGHEST_BID_CENTS);
	}

	public void open(Instant now) {
		if (this.status != AuctionStatus.SCHEDULED || now.isBefore(this.startsAt)) {
			throw new IllegalStateException("Cannot open: status " + this.status + ", starts at " + this.startsAt);
		}
		this.status = AuctionStatus.OPEN;
	}

	public void close(Instant now) {
		if (this.status != AuctionStatus.OPEN || now.isBefore(this.endsAt)) {
			throw new IllegalStateException("Cannot close: status " + this.status + ", ends at " + this.endsAt);
		}
		this.status = AuctionStatus.CLOSED;
	}

	public Long getId() {
		return this.id;
	}

	public long getSellerId() {
		return this.sellerId;
	}

	public String getTitle() {
		return this.title;
	}

	public String getImageKey() {
		return this.imageKey;
	}

	public long getStartPriceCents() {
		return this.startPriceCents;
	}

	public long getMinIncrementCents() {
		return this.minIncrementCents;
	}

	public long getCurrentPriceCents() {
		return this.currentPriceCents;
	}

	public Long getCurrentBidderId() {
		return this.currentBidderId;
	}

	public AuctionStatus getStatus() {
		return this.status;
	}

	public Instant getStartsAt() {
		return this.startsAt;
	}

	public Instant getEndsAt() {
		return this.endsAt;
	}

	public long getVersion() {
		return this.version;
	}

}
