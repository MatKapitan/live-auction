package com.liveauction.bidding;

public class ClientBidIdReusedException extends RuntimeException {

	public ClientBidIdReusedException() {
		super("This clientBidId was already used for a different bid");
	}

}
