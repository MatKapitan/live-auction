package com.liveauction.bidding;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Something that has happened: this bid was accepted. It contains everything a screen needs to show
 * it, so nobody has to ask the server again.
 * @param version the version of the auction after this bid. Events can arrive late or twice, and the
 * version tells which one is newer.
 */
public record BidPlaced(UUID eventId, long auctionId, long version, long bidId, long bidderId, String bidderName,
		long amountCents, long minimumNextCents, long maximumNextCents, Instant endsAt, Instant occurredAt) {

	@JsonProperty
	public String type() {
		return "BidPlaced";
	}

}
