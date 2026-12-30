package com.liveauction.live.internal;

import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;

/**
 * Browsers may listen to single auctions and nothing else. Bids go over HTTP, where the login and the
 * CSRF token are checked. Without this class, anybody could send a false BidPlaced to all viewers.
 */
class OnlyListening implements ChannelInterceptor {

	/** Exactly one auction. The broker also understands patterns like /topic/**, so a loose check is not enough. */
	private static final Pattern ONE_AUCTION = Pattern.compile(Pattern.quote(WebSocketConfig.AUCTION_TOPIC) + "\\d{1,19}");

	@Override
	public Message<?> preSend(Message<?> message, MessageChannel channel) {
		var headers = StompHeaderAccessor.wrap(message);
		if (!isAllowed(headers.getCommand(), headers.getDestination())) {
			// Spring answers with an ERROR frame and closes the connection.
			throw new MessagingException("Browsers can only listen to single auctions");
		}
		return message;
	}

	private static boolean isAllowed(StompCommand command, String destination) {
		return switch (command) {
			case null -> true; // a sign of life has no command
			case CONNECT, STOMP, UNSUBSCRIBE, DISCONNECT -> true;
			case SUBSCRIBE -> destination != null && ONE_AUCTION.matcher(destination).matches();
			default -> false;
		};
	}

}
