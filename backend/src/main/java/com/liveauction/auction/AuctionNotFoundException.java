package com.liveauction.auction;

public class AuctionNotFoundException extends RuntimeException {

	public AuctionNotFoundException(long auctionId) {
		super("There is no auction " + auctionId);
	}

}
