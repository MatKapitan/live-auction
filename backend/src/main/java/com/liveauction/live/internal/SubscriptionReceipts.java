package com.liveauction.live.internal;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ExecutorChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;

/**
 * Tells the browser when its subscription really works. The STOMP standard has a "receipt" for that,
 * but Spring's built-in broker ignores it. The page needs it: it loads the auction only after the
 * receipt, so no bid can slip in between loading and listening.
 */
class SubscriptionReceipts implements ExecutorChannelInterceptor {

	private final MessageChannel toBrowsers;

	SubscriptionReceipts(MessageChannel toBrowsers) {
		this.toBrowsers = toBrowsers;
	}

	@Override
	public void afterMessageHandled(Message<?> message, MessageChannel channel, MessageHandler handler, Exception ex) {
		var headers = StompHeaderAccessor.wrap(message);
		if (ex == null && handler instanceof SimpleBrokerMessageHandler && headers.getReceipt() != null
				&& headers.getCommand() == StompCommand.SUBSCRIBE) {
			var receipt = StompHeaderAccessor.create(StompCommand.RECEIPT);
			receipt.setReceiptId(headers.getReceipt());
			receipt.setSessionId(headers.getSessionId());
			this.toBrowsers.send(MessageBuilder.createMessage(new byte[0], receipt.getMessageHeaders()));
		}
	}

}
