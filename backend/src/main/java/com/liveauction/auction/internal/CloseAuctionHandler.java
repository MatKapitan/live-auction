package com.liveauction.auction.internal;

import java.time.Clock;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.auction.CloseAuctionCommand;

/**
 * Closes one auction. This changes the auction row, so it also raises the version: a bid that is
 * being decided at the same moment loses, tries again, and sees the closed auction.
 */
@Component
public class CloseAuctionHandler {

	private final AuctionRepository auctions;

	private final Clock clock;

	CloseAuctionHandler(AuctionRepository auctions, Clock clock) {
		this.auctions = auctions;
		this.clock = clock;
	}

	/** @return false if the auction has not ended, is already closed, or is locked by somebody else right now */
	@Transactional
	public boolean handle(CloseAuctionCommand command) {
		var now = this.clock.instant();
		var auction = this.auctions.lockToClose(command.auctionId(), now);
		auction.ifPresent(ended -> ended.close(now));
		return auction.isPresent();
	}

}
