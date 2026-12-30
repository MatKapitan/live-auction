package com.liveauction.live;

import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import static org.assertj.core.api.Assertions.assertThat;

/** A browser that watches auctions over a real WebSocket. It has no login. */
class LiveViewer extends StompSessionHandlerAdapter implements AutoCloseable {

	private static final int SECONDS = 5;

	private static final WebSocketStompClient CLIENT = client();

	private final BlockingQueue<String> events = new LinkedBlockingQueue<>();

	private final CompletableFuture<Void> disconnected = new CompletableFuture<>();

	private final StompSession session;

	LiveViewer(int port) throws Exception {
		this(port, "http://localhost:" + port);
	}

	/** @param origin the website whose JavaScript opens the connection */
	LiveViewer(int port, String origin) throws Exception {
		var handshake = new WebSocketHttpHeaders();
		handshake.setOrigin(origin);
		this.session = CLIENT.connectAsync("ws://localhost:" + port + "/ws", handshake, this)
			.get(SECONDS, TimeUnit.SECONDS);
		this.session.setAutoReceipt(true);
	}

	private static WebSocketStompClient client() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setDaemon(true);
		scheduler.initialize();
		var client = new WebSocketStompClient(new StandardWebSocketClient());
		client.setTaskScheduler(scheduler);
		return client;
	}

	/** Returns when the server has confirmed the subscription. From then on, no event may be missing. */
	LiveViewer watch(long auctionId) throws InterruptedException {
		var confirmed = new CountDownLatch(1);
		subscribe("/topic/auctions/" + auctionId).addReceiptTask(confirmed::countDown);
		assertThat(confirmed.await(SECONDS, TimeUnit.SECONDS)).as("the server confirmed the subscription").isTrue();
		return this;
	}

	StompSession.Subscription subscribe(String destination) {
		return this.session.subscribe(destination, this);
	}

	void send(String destination, String text) {
		this.session.send(destination, text.getBytes());
	}

	/** The next event as JSON, or null if none arrives. */
	String next() throws InterruptedException {
		return this.events.poll(SECONDS, TimeUnit.SECONDS);
	}

	/** The events that have arrived and were not read yet. */
	List<String> unread() {
		return List.copyOf(this.events);
	}

	void waitUntilServerDisconnects() throws Exception {
		this.disconnected.get(SECONDS, TimeUnit.SECONDS);
	}

	@Override
	public Type getPayloadType(StompHeaders headers) {
		return byte[].class;
	}

	@Override
	public void handleFrame(StompHeaders headers, Object payload) {
		if (headers.getSubscription() != null) {
			this.events.add(new String((byte[]) payload));
		}
	}

	@Override
	public void handleTransportError(StompSession session, Throwable exception) {
		this.disconnected.complete(null);
	}

	@Override
	public void close() {
		if (this.session.isConnected()) {
			this.session.disconnect();
		}
	}

}
