package com.liveauction.bidding.internal;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.liveauction.auction.AuctionService;
import com.liveauction.auction.AuctionStatus;
import com.liveauction.auction.AuctionView;
import com.liveauction.user.CurrentUser;

@RestController
class MyBidsController {

	private static final Limit NEWEST = Limit.of(100);

	private final BidRepository bids;

	private final AuctionService auctions;

	private final CurrentUser currentUser;

	MyBidsController(BidRepository bids, AuctionService auctions, CurrentUser currentUser) {
		this.bids = bids;
		this.auctions = auctions;
		this.currentUser = currentUser;
	}

	@GetMapping("/api/me/bids")
	List<MyBid> myBids() {
		var me = this.currentUser.id();
		var highestBids = this.bids.findHighestBids(me, NEWEST);
		var auctionsById = this.auctions
			.getAll(highestBids.stream().map(BidRepository.HighestBid::getAuctionId).toList())
			.stream()
			.collect(Collectors.toMap(AuctionView::id, Function.identity()));
		return highestBids.stream().map(highest -> {
			var auction = auctionsById.get(highest.getAuctionId());
			return new MyBid(auction.id(), auction.title(), auction.imageKey(), highest.getHighestCents(),
					auction.currentPriceCents(), auction.endsAt(), resultFor(me, auction));
		}).toList();
	}

	private static Result resultFor(long bidderId, AuctionView auction) {
		boolean leading = auction.currentBidderId() != null && auction.currentBidderId() == bidderId;
		if (auction.status() == AuctionStatus.CLOSED) {
			return leading ? Result.WON : Result.LOST;
		}
		return leading ? Result.WINNING : Result.LOSING;
	}

	enum Result {

		WINNING, LOSING, WON, LOST

	}

	record MyBid(long auctionId, String title, String imageKey, long myHighestCents, long currentPriceCents,
			Instant endsAt, Result result) {
	}

}
