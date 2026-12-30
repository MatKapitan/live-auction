package com.liveauction.auction.internal;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.liveauction.auction.AuctionService;
import com.liveauction.auction.AuctionStatus;
import com.liveauction.auction.AuctionView;
import com.liveauction.auction.CreateAuctionCommand;
import com.liveauction.user.CurrentUser;

@RestController
@RequestMapping("/api/auctions")
class AuctionController {

	private final AuctionService auctions;

	private final CurrentUser currentUser;

	private final Clock clock;

	AuctionController(AuctionService auctions, CurrentUser currentUser, Clock clock) {
		this.auctions = auctions;
		this.currentUser = currentUser;
		this.clock = clock;
	}

	@GetMapping
	List<AuctionResponse> list(@RequestParam(defaultValue = "OPEN") AuctionStatus status) {
		return this.auctions.list(status).stream().map(this::toResponse).toList();
	}

	@GetMapping("/{auctionId}")
	AuctionResponse get(@PathVariable long auctionId) {
		return toResponse(this.auctions.get(auctionId));
	}

	@PostMapping
	ResponseEntity<AuctionResponse> create(@Valid @RequestBody CreateAuctionRequest request) {
		var created = this.auctions.create(new CreateAuctionCommand(this.currentUser.id(), request.title().strip(),
				request.imageKey(), request.startPriceCents(), request.minIncrementCents(), request.startsAt(),
				request.endsAt()));
		return ResponseEntity.created(URI.create("/api/auctions/" + created.id())).body(toResponse(created));
	}

	private AuctionResponse toResponse(AuctionView auction) {
		return new AuctionResponse(auction, this.clock.instant());
	}

	/** The browser compares serverTime with its own clock, so the countdown is right even if that clock is wrong. */
	record AuctionResponse(@JsonUnwrapped AuctionView auction, Instant serverTime) {
	}

	record CreateAuctionRequest(@NotBlank @Size(max = 120) String title, @NotNull String imageKey,
			@NotNull @Min(1) @Max(100_000_000) Long startPriceCents,
			@NotNull @Min(1) @Max(100_000_000) Long minIncrementCents, Instant startsAt, @NotNull Instant endsAt) {
	}

}
