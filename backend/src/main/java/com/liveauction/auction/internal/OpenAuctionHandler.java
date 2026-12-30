package com.liveauction.auction.internal;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OpenAuctionHandler {

	private final AuctionRepository auctions;

	private final Clock clock;

	OpenAuctionHandler(AuctionRepository auctions, Clock clock) {
		this.auctions = auctions;
		this.clock = clock;
	}

	/** @return false if the auction is not due, already open, or locked by somebody else right now */
	@Transactional
	public boolean handle(long auctionId) {
		var now = this.clock.instant();
		var auction = this.auctions.lockToOpen(auctionId, now);
		auction.ifPresent(due -> due.open(now));
		return auction.isPresent();
	}

}
