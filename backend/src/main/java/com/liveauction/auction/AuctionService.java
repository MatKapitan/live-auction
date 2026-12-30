package com.liveauction.auction;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.auction.internal.AuctionRepository;

/** Everything that other modules may do with auctions. */
@Service
public class AuctionService {

	private final AuctionRepository auctions;

	AuctionService(AuctionRepository auctions) {
		this.auctions = auctions;
	}

	/**
	 * Applies a bid to the auction, in the transaction of the caller.
	 * @throws org.springframework.dao.OptimisticLockingFailureException if another transaction
	 * changed the auction first. The caller must then start again in a new transaction.
	 */
	@Transactional
	public BidDecision applyBid(long auctionId, long bidderId, long amountCents, Instant now) {
		var auction = this.auctions.findById(auctionId).orElseThrow(() -> new AuctionNotFoundException(auctionId));
		var rejection = auction.placeBid(bidderId, amountCents, now);
		if (rejection.isPresent()) {
			return new BidDecision.Rejected(rejection.get(), auction.minimumNextCents());
		}
		this.auctions.saveAndFlush(auction); // a version conflict appears here
		return new BidDecision.Accepted(auctionId, auction.getVersion(), amountCents, auction.getEndsAt());
	}

}
