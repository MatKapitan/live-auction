package com.liveauction.bidding.internal;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BidRepository extends JpaRepository<Bid, Long> {

	Optional<Bid> findByBidderIdAndClientBidId(long bidderId, UUID clientBidId);

}
