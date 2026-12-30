package com.liveauction.bidding.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BidRepository extends JpaRepository<Bid, Long> {

	Optional<Bid> findByBidderIdAndClientBidId(long bidderId, UUID clientBidId);

	List<Bid> findByAuctionIdAndIdLessThanOrderByIdDesc(long auctionId, long before, Limit limit);

	/** The auctions with a bid from this bidder, the one with the newest bid first. */
	@Query("""
			SELECT b.auctionId AS auctionId, MAX(b.amountCents) AS highestCents
			FROM Bid b WHERE b.bidderId = :bidderId
			GROUP BY b.auctionId ORDER BY MAX(b.id) DESC
			""")
	List<HighestBid> findHighestBids(long bidderId, Limit limit);

	interface HighestBid {

		long getAuctionId();

		long getHighestCents();

	}

}
