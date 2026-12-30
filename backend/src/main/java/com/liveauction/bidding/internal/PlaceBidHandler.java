package com.liveauction.bidding.internal;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.resilience.annotation.Retryable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.auction.AuctionService;
import com.liveauction.auction.BidDecision;
import com.liveauction.bidding.BidPlaced;
import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.ClientBidIdReusedException;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.user.UserService;

/**
 * Decides one bid in one short transaction. If another bid on the same auction commits first, the
 * transaction is rolled back and Spring calls this method again, in a new transaction.
 */
@Component
public class PlaceBidHandler {

	private final AuctionService auctions;

	private final BidRepository bids;

	private final UserService users;

	private final ApplicationEventPublisher events;

	private final Clock clock;

	PlaceBidHandler(AuctionService auctions, BidRepository bids, UserService users, ApplicationEventPublisher events,
			Clock clock) {
		this.auctions = auctions;
		this.bids = bids;
		this.users = users;
		this.events = events;
		this.clock = clock;
	}

	/** Waits 10 ms, give or take 10, before each retry. Spring's default of 1 second is far too slow here. */
	@Transactional
	@Retryable(includes = OptimisticLockingFailureException.class, maxRetries = 8, delay = 10, jitter = 10)
	public BidResult handle(PlaceBidCommand command) {
		var earlier = answerToEarlierRequest(command);
		if (earlier.isPresent()) {
			return earlier.get();
		}

		var now = this.clock.instant();
		return switch (this.auctions.applyBid(command.auctionId(), command.bidderId(), command.amountCents(), now)) {
			case BidDecision.Accepted accepted -> toAnswer(save(command, accepted, now));
			// The same request may have arrived twice, and its twin committed after our first look. Then the
			// auction refused this bid only because of the twin, and the right answer is the twin's answer.
			case BidDecision.Rejected rejected -> answerToEarlierRequest(command)
				.orElseGet(() -> new BidResult.Rejected(rejected.reason(), rejected.minimumNextCents()));
		};
	}

	/** The event reaches its listeners only after the commit. If this transaction is rolled back, it is forgotten. */
	private Bid save(PlaceBidCommand command, BidDecision.Accepted accepted, Instant now) {
		var bid = this.bids.save(new Bid(command.auctionId(), command.bidderId(), command.amountCents(),
				command.clientBidId(), now, accepted.version()));
		var bidderName = this.users.displayNames(List.of(command.bidderId())).get(command.bidderId());
		this.events.publishEvent(new BidPlaced(UUID.randomUUID(), command.auctionId(), accepted.version(), bid.getId(),
				command.bidderId(), bidderName, command.amountCents(), accepted.minimumNextCents(),
				accepted.maximumNextCents(), accepted.endsAt(), now));
		return bid;
	}

	private Optional<BidResult> answerToEarlierRequest(PlaceBidCommand command) {
		return this.bids.findByBidderIdAndClientBidId(command.bidderId(), command.clientBidId()).map(bid -> {
			if (bid.getAuctionId() != command.auctionId() || bid.getAmountCents() != command.amountCents()) {
				throw new ClientBidIdReusedException();
			}
			return toAnswer(bid);
		});
	}

	private static BidResult toAnswer(Bid bid) {
		return new BidResult.Accepted(bid.getId(), bid.getAuctionId(), bid.getAmountCents(), bid.getAuctionVersion());
	}

}
