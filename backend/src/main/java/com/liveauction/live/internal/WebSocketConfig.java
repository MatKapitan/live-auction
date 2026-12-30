package com.liveauction.live.internal;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/** Browsers connect to /ws and listen to one topic per auction. */
@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

	static final String AUCTION_TOPIC = "/topic/auctions/";

	private final TaskScheduler heartbeats;

	private final MessageChannel toBrowsers;

	/** Lazy, because Spring creates these two with the help of this class. */
	WebSocketConfig(@Lazy TaskScheduler messageBrokerTaskScheduler, @Lazy MessageChannel clientOutboundChannel) {
		this.heartbeats = messageBrokerTaskScheduler;
		this.toBrowsers = clientOutboundChannel;
	}

	/** Spring accepts only pages from our own address here, unless we list others. */
	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws");
	}

	/**
	 * We send a sign of life every 5 seconds, so a browser notices a dead connection. We expect none
	 * back: browsers slow down hidden tabs, and we would throw out people who are still there.
	 */
	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic")
			.setHeartbeatValue(new long[] { 5000, 0 })
			.setTaskScheduler(this.heartbeats);
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(new OnlyListening(), new SubscriptionReceipts(this.toBrowsers));
	}

	/** Browsers only send a few short lines. */
	@Override
	public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
		registration.setMessageSizeLimit(4096);
	}

}
