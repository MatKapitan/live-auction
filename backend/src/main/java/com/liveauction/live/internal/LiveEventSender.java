package com.liveauction.live.internal;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import com.liveauction.auction.AuctionClosed;
import com.liveauction.bidding.BidPlaced;

/**
 * Tells every browser that watches an auction what has happened. It runs only after the commit, so no
 * screen ever shows a bid that was rolled back.
 */
@Component
class LiveEventSender {

	private final SimpMessagingTemplate browsers;

	LiveEventSender(SimpMessagingTemplate browsers) {
		this.browsers = browsers;
	}

	@TransactionalEventListener
	void on(BidPlaced event) {
		send(event.auctionId(), event);
	}

	@TransactionalEventListener
	void on(AuctionClosed event) {
		send(event.auctionId(), event);
	}

	private void send(long auctionId, Object event) {
		this.browsers.convertAndSend(WebSocketConfig.AUCTION_TOPIC + auctionId, event);
	}

}
