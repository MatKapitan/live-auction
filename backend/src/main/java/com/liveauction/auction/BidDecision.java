package com.liveauction.auction;

import java.time.Instant;

/** What an auction decided about a bid. A rejection is a normal result, not an exception. */
public sealed interface BidDecision {

	record Accepted(long auctionId, long version, long amountCents, long minimumNextCents, long maximumNextCents,
			Instant endsAt) implements BidDecision {
	}

	record Rejected(RejectReason reason, long minimumNextCents) implements BidDecision {
	}

}
