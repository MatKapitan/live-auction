package com.liveauction.auction.internal;

import java.time.Clock;
import java.util.List;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.liveauction.auction.CloseAuctionCommand;

/**
 * Opens and closes auctions on time. Several app copies may run this job at once. Each auction has
 * its own transaction, so one broken auction cannot stop the others.
 */
@Component
public class AuctionLifecycleJob {

	private static final Logger log = LoggerFactory.getLogger(AuctionLifecycleJob.class);

	private static final Limit BATCH = Limit.of(50);

	private final AuctionRepository auctions;

	private final OpenAuctionHandler openAuction;

	private final CloseAuctionHandler closeAuction;

	private final Clock clock;

	AuctionLifecycleJob(AuctionRepository auctions, OpenAuctionHandler openAuction, CloseAuctionHandler closeAuction,
			Clock clock) {
		this.auctions = auctions;
		this.openAuction = openAuction;
		this.closeAuction = closeAuction;
		this.clock = clock;
	}

	/** Opens first, so an auction that was missed completely is opened and closed in one run. */
	@Scheduled(fixedDelay = 1000)
	public void run() {
		openDue();
		closeEnded();
	}

	int openDue() {
		return handleEach("open", this.auctions.findIdsToOpen(this.clock.instant(), BATCH), this.openAuction::handle);
	}

	int closeEnded() {
		return handleEach("close", this.auctions.findIdsToClose(this.clock.instant(), BATCH),
				id -> this.closeAuction.handle(new CloseAuctionCommand(id)));
	}

	private static int handleEach(String action, List<Long> auctionIds, Predicate<Long> handler) {
		int done = 0;
		for (var id : auctionIds) {
			try {
				if (handler.test(id)) {
					done++;
				}
			}
			catch (RuntimeException ex) {
				log.error("Could not {} auction {}", action, id, ex);
			}
		}
		return done;
	}

}
