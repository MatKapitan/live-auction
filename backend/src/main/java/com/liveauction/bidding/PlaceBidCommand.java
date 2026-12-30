package com.liveauction.bidding;

import java.util.UUID;

/**
 * One wish to bid.
 * @param clientBidId made by the browser, once per bid. If the same request arrives again, for
 * example after a double click or a lost answer, it is recognised and not counted twice.
 */
public record PlaceBidCommand(long auctionId, long bidderId, long amountCents, UUID clientBidId) {
}
