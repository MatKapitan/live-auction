package com.liveauction.bidding.internal;

import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.liveauction.bidding.BidResult;
import com.liveauction.bidding.PlaceBidCommand;
import com.liveauction.user.CurrentUser;

@RestController
@RequestMapping("/api/auctions/{auctionId}/bids")
class BidController {

	private final PlaceBidHandler placeBid;

	private final CurrentUser currentUser;

	BidController(PlaceBidHandler placeBid, CurrentUser currentUser) {
		this.placeBid = placeBid;
		this.currentUser = currentUser;
	}

	@PostMapping
	ResponseEntity<BidResult> placeBid(@PathVariable long auctionId, @Valid @RequestBody PlaceBidRequest request) {
		var result = this.placeBid.handle(new PlaceBidCommand(auctionId, this.currentUser.id(), request.amountCents(),
				request.clientBidId()));
		var status = switch (result) {
			case BidResult.Accepted accepted -> HttpStatus.CREATED;
			case BidResult.Rejected rejected -> HttpStatus.CONFLICT;
		};
		return ResponseEntity.status(status).body(result);
	}

	/** At most €1,000,000. There is no bidder here: the bidder is always the logged-in user. */
	record PlaceBidRequest(@NotNull @Min(1) @Max(100_000_000) Long amountCents, @NotNull UUID clientBidId) {
	}

}
