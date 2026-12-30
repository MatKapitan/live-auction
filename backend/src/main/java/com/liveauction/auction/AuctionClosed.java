package com.liveauction.auction;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Something that has happened: the auction is over.
 * @param winnerId null if nobody made a bid, like winnerName
 */
public record AuctionClosed(UUID eventId, long auctionId, long version, Long winnerId, String winnerName,
		long finalPriceCents, Instant occurredAt) {

	@JsonProperty
	public String type() {
		return "AuctionClosed";
	}

}
