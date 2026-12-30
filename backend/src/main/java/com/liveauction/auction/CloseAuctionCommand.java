package com.liveauction.auction;

/** The wish to close one auction whose end time has passed. */
public record CloseAuctionCommand(long auctionId) {
}
