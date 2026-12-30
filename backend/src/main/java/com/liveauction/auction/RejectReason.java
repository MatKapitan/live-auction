package com.liveauction.auction;

/** Why a bid was refused. The browser shows a message for each one. */
public enum RejectReason {

	NOT_STARTED, AUCTION_CLOSED, OWN_AUCTION, ALREADY_LEADING, BELOW_MINIMUM, ABOVE_MAXIMUM

}
