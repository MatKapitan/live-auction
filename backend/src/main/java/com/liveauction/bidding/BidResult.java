package com.liveauction.bidding;

import com.liveauction.auction.RejectReason;

/** The answer to a {@link PlaceBidCommand}. */
public sealed interface BidResult {

	record Accepted(long bidId, long auctionId, long amountCents, long version) implements BidResult {
	}

	record Rejected(RejectReason reason, long minimumNextCents) implements BidResult {
	}

}
