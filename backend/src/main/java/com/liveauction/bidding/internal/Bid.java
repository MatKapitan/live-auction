package com.liveauction.bidding.internal;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** An accepted bid. It never changes, and rejected bids are not saved. */
@Entity
@Table(name = "bids")
public class Bid {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private long auctionId;

	private long bidderId;

	private long amountCents;

	private UUID clientBidId;

	private Instant placedAt;

	private long auctionVersion;

	/** For Hibernate only. */
	protected Bid() {
	}

	public Bid(long auctionId, long bidderId, long amountCents, UUID clientBidId, Instant placedAt,
			long auctionVersion) {
		this.auctionId = auctionId;
		this.bidderId = bidderId;
		this.amountCents = amountCents;
		this.clientBidId = clientBidId;
		this.placedAt = placedAt;
		this.auctionVersion = auctionVersion;
	}

	public Long getId() {
		return this.id;
	}

	public long getAuctionId() {
		return this.auctionId;
	}

	public long getBidderId() {
		return this.bidderId;
	}

	public long getAmountCents() {
		return this.amountCents;
	}

	public UUID getClientBidId() {
		return this.clientBidId;
	}

	public Instant getPlacedAt() {
		return this.placedAt;
	}

	public long getAuctionVersion() {
		return this.auctionVersion;
	}

}
