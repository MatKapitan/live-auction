package com.liveauction.auction;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.auction.internal.Auction;
import com.liveauction.auction.internal.AuctionRepository;
import com.liveauction.user.UserService;

/** Everything that other modules may do with auctions. */
@Service
public class AuctionService {

	/** The pictures that a seller can choose from. Uploads are not allowed on a public demo. */
	static final Set<String> IMAGE_KEYS = Set.of("bicycle", "camera", "guitar", "lamp", "painting", "typewriter",
			"vase", "watch");

	private static final Duration LONGEST = Duration.ofDays(7);

	private static final int LIST_SIZE = 100;

	private final AuctionRepository auctions;

	private final UserService users;

	private final Clock clock;

	AuctionService(AuctionRepository auctions, UserService users, Clock clock) {
		this.auctions = auctions;
		this.users = users;
		this.clock = clock;
	}

	/**
	 * Applies a bid to the auction, in the transaction of the caller.
	 * @throws org.springframework.dao.OptimisticLockingFailureException if another transaction
	 * changed the auction first. The caller must then start again in a new transaction.
	 */
	@Transactional
	public BidDecision applyBid(long auctionId, long bidderId, long amountCents, Instant now) {
		var auction = find(auctionId);
		var rejection = auction.placeBid(bidderId, amountCents, now);
		if (rejection.isPresent()) {
			return new BidDecision.Rejected(rejection.get(), auction.minimumNextCents());
		}
		this.auctions.saveAndFlush(auction); // a version conflict appears here
		return new BidDecision.Accepted(auctionId, auction.getVersion(), amountCents, auction.minimumNextCents(),
				auction.maximumNextCents(), auction.getEndsAt());
	}

	public AuctionView create(CreateAuctionCommand command) {
		var now = this.clock.instant();
		var startsAt = command.startsAt() == null || command.startsAt().isBefore(now) ? now : command.startsAt();
		if (!IMAGE_KEYS.contains(command.imageKey())) {
			throw new InvalidAuctionException("Unknown picture. Choose one of " + IMAGE_KEYS.stream().sorted().toList());
		}
		if (!command.endsAt().isAfter(startsAt)) {
			throw new InvalidAuctionException("The auction must end after it starts");
		}
		if (command.endsAt().isAfter(now.plus(LONGEST))) {
			throw new InvalidAuctionException("The auction must end within " + LONGEST.toDays() + " days");
		}
		var auction = this.auctions.save(new Auction(command.sellerId(), command.title(), command.imageKey(),
				command.startPriceCents(), command.minIncrementCents(), startsAt, command.endsAt(), now));
		return toViews(List.of(auction)).getFirst();
	}

	public AuctionView get(long auctionId) {
		return toViews(List.of(find(auctionId))).getFirst();
	}

	public List<AuctionView> getAll(Collection<Long> auctionIds) {
		return toViews(this.auctions.findAllById(auctionIds));
	}

	/** At most 100 auctions, the next one to end first. */
	public List<AuctionView> list(AuctionStatus status) {
		return toViews(this.auctions.findByStatusOrderByEndsAtAscIdAsc(status, Limit.of(LIST_SIZE)));
	}

	/** The auctions of one seller that still accept bids. */
	public List<AuctionView> openAuctionsOf(long sellerId) {
		return toViews(this.auctions.findBySellerIdAndStatusAndEndsAtAfter(sellerId, AuctionStatus.OPEN,
				this.clock.instant()));
	}

	private Auction find(long auctionId) {
		return this.auctions.findById(auctionId).orElseThrow(() -> new AuctionNotFoundException(auctionId));
	}

	private List<AuctionView> toViews(List<Auction> found) {
		var names = this.users.displayNames(found.stream()
			.flatMap(auction -> Stream.of(auction.getSellerId(), auction.getCurrentBidderId()))
			.filter(Objects::nonNull)
			.collect(Collectors.toSet()));
		return found.stream()
			.map(auction -> new AuctionView(auction.getId(), auction.getTitle(), auction.getImageKey(),
					auction.getSellerId(), names.get(auction.getSellerId()), auction.getStatus(),
					auction.getStartPriceCents(), auction.getMinIncrementCents(), auction.getCurrentPriceCents(),
					auction.minimumNextCents(), auction.maximumNextCents(), auction.getCurrentBidderId(),
					auction.getCurrentBidderId() == null ? null : names.get(auction.getCurrentBidderId()),
					auction.getStartsAt(), auction.getEndsAt(), auction.getVersion()))
			.toList();
	}

}
