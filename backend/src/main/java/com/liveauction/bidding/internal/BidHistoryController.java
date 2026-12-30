package com.liveauction.bidding.internal;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.data.domain.Limit;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.liveauction.auction.AuctionService;
import com.liveauction.user.UserService;

@RestController
class BidHistoryController {

	private final BidRepository bids;

	private final AuctionService auctions;

	private final UserService users;

	BidHistoryController(BidRepository bids, AuctionService auctions, UserService users) {
		this.bids = bids;
		this.auctions = auctions;
		this.users = users;
	}

	/**
	 * Newest first. The next page starts before the last bid of this one, not at a page number: new
	 * bids push the numbers along, and a reader would see the same bids twice.
	 */
	@GetMapping("/api/auctions/{auctionId}/bids")
	History history(@PathVariable long auctionId, @RequestParam(defaultValue = "" + Long.MAX_VALUE) long before,
			@RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
		this.auctions.get(auctionId); // answers 404 for an unknown auction
		var found = this.bids.findByAuctionIdAndIdLessThanOrderByIdDesc(auctionId, before, Limit.of(size + 1));
		var page = found.stream().limit(size).toList();
		var names = this.users.displayNames(page.stream().map(Bid::getBidderId).collect(Collectors.toSet()));
		return new History(page.stream()
			.map(bid -> new HistoryEntry(bid.getId(), bid.getBidderId(), names.get(bid.getBidderId()),
					bid.getAmountCents(), bid.getPlacedAt(), bid.getAuctionVersion()))
			.toList(), found.size() > size ? page.getLast().getId() : null);
	}

	/** @param nextBefore the value of "before" for the next page, or null on the last page */
	record History(List<HistoryEntry> bids, Long nextBefore) {
	}

	record HistoryEntry(long bidId, long bidderId, String bidderName, long amountCents, Instant placedAt,
			long version) {
	}

}
