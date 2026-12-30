package com.liveauction.auction.internal;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.liveauction.auction.AuctionStatus;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

	List<Auction> findByStatusOrderByEndsAtAscIdAsc(AuctionStatus status, Limit limit);

	List<Auction> findBySellerIdAndStatusAndEndsAtAfter(long sellerId, AuctionStatus status, Instant now);

	@Query("SELECT a.id FROM Auction a WHERE a.status = SCHEDULED AND a.startsAt <= :now ORDER BY a.startsAt")
	List<Long> findIdsToOpen(Instant now, Limit limit);

	@Query("SELECT a.id FROM Auction a WHERE a.status = OPEN AND a.endsAt <= :now ORDER BY a.endsAt")
	List<Long> findIdsToClose(Instant now, Limit limit);

	/**
	 * Locks the row until the end of the transaction. SKIP LOCKED: if another app copy or a bid holds
	 * the row, the answer is empty at once instead of waiting, and the job tries again a second later.
	 */
	@Query(nativeQuery = true, value = """
			SELECT * FROM auctions
			WHERE id = :id AND status = 'SCHEDULED' AND starts_at <= :now
			FOR UPDATE SKIP LOCKED
			""")
	Optional<Auction> lockToOpen(long id, Instant now);

	/** See {@link #lockToOpen}. */
	@Query(nativeQuery = true, value = """
			SELECT * FROM auctions
			WHERE id = :id AND status = 'OPEN' AND ends_at <= :now
			FOR UPDATE SKIP LOCKED
			""")
	Optional<Auction> lockToClose(long id, Instant now);

}
