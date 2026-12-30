package com.liveauction.auction;

import java.time.Instant;

/** An auction as other modules and the browser see it. */
public record AuctionView(long id, String title, String imageKey, long sellerId, String sellerName,
		AuctionStatus status, long startPriceCents, long minIncrementCents, long currentPriceCents,
		long minimumNextCents, long maximumNextCents, Long currentBidderId, String currentBidderName, Instant startsAt, Instant endsAt,
		long version) {
}
