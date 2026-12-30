package com.liveauction.auction.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.auction.AuctionClosed;
import com.liveauction.auction.CloseAuctionCommand;
import com.liveauction.user.UserService;

/**
 * Closes one auction. This changes the auction row, so it also raises the version: a bid that is
 * being decided at the same moment loses, tries again, and sees the closed auction.
 */
@Component
public class CloseAuctionHandler {

	private final AuctionRepository auctions;

	private final UserService users;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	CloseAuctionHandler(AuctionRepository auctions, UserService users, ApplicationEventPublisher events, Clock clock) {
		this.auctions = auctions;
		this.users = users;
		this.events = events;
		this.clock = clock;
	}

	/** @return false if the auction has not ended, is already closed, or is locked by somebody else right now */
	@Transactional
	public boolean handle(CloseAuctionCommand command) {
		var now = this.clock.instant();
		var auction = this.auctions.lockToClose(command.auctionId(), now);
		auction.ifPresent(ended -> close(ended, now));
		return auction.isPresent();
	}

	/** The event reaches its listeners only after the commit. */
	private void close(Auction auction, Instant now) {
		auction.close(now);
		this.auctions.flush(); // raises the version, which the event needs
		var winnerId = auction.getCurrentBidderId();
		var winnerName = winnerId == null ? null : this.users.displayNames(List.of(winnerId)).get(winnerId);
		this.events.publishEvent(new AuctionClosed(UUID.randomUUID(), auction.getId(), auction.getVersion(), winnerId,
				winnerName, auction.getCurrentPriceCents(), now));
	}

}
