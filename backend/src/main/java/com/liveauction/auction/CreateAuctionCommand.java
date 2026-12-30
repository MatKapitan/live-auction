package com.liveauction.auction;

import java.time.Instant;

/** @param startsAt null means now */
public record CreateAuctionCommand(long sellerId, String title, String imageKey, long startPriceCents,
		long minIncrementCents, Instant startsAt, Instant endsAt) {
}
