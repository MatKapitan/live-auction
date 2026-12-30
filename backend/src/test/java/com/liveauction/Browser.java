package com.liveauction;

import java.io.IOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import com.jayway.jsonpath.JsonPath;

/** Behaves like one browser with our React app: real HTTP, its own cookies, and the CSRF header. */
public class Browser {

	private static final AtomicInteger COUNT = new AtomicInteger();

	private final String address;

	private final CookieManager cookies = new CookieManager();

	private final HttpClient http = HttpClient.newBuilder().cookieHandler(this.cookies).build();

	/** The address on the internet that our proxy (Caddy) would report for this browser. */
	private final String ipAddress;

	/** Every browser gets its own address, so tests do not share a rate limit. */
	public Browser(int port) {
		this(port, nextIpAddress());
	}

	public Browser(int port, String ipAddress) {
		this.address = "http://localhost:" + port;
		this.ipAddress = ipAddress;
	}

	private static String nextIpAddress() {
		int number = COUNT.incrementAndGet();
		return "198.18.%d.%d".formatted(number / 256 % 256, number % 256);
	}

	public HttpResponse<String> get(String path) {
		return send(HttpRequest.newBuilder(URI.create(this.address + path)));
	}

	public HttpResponse<String> postJson(String path, String json) {
		return post(path, "application/json", json);
	}

	public HttpResponse<String> login(String username, String password) {
		return post("/api/auth/login", "application/x-www-form-urlencoded",
				"username=" + encode(username) + "&password=" + encode(password));
	}

	/** Creates a demo user, logs in, and fetches the new CSRF token, as the demo button will do. */
	public Browser enterAsDemoBidder() {
		get("/api/auth/me");
		var demo = postJson("/api/auth/demo", "").body();
		login(JsonPath.read(demo, "$.username"), JsonPath.read(demo, "$.password"));
		get("/api/auth/me");
		return this;
	}

	public Optional<String> cookie(String name) {
		return this.cookies.getCookieStore()
			.getCookies()
			.stream()
			.filter(cookie -> cookie.getName().equals(name))
			.map(HttpCookie::getValue)
			.findFirst();
	}

	/** A second browser with the same cookies, for example after the server moved. */
	public Browser sameUserOn(int port) {
		var other = new Browser(port);
		this.cookies.getCookieStore()
			.getCookies()
			.forEach(cookie -> other.cookies.getCookieStore().add(URI.create(other.address), cookie));
		return other;
	}

	private HttpResponse<String> post(String path, String contentType, String body) {
		var request = HttpRequest.newBuilder(URI.create(this.address + path))
			.header("Content-Type", contentType)
			.POST(BodyPublishers.ofString(body));
		cookie("XSRF-TOKEN").ifPresent(token -> request.header("X-XSRF-TOKEN", token));
		return send(request);
	}

	private HttpResponse<String> send(HttpRequest.Builder request) {
		request.header("X-Forwarded-For", this.ipAddress);
		try {
			return this.http.send(request.build(), BodyHandlers.ofString());
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(ex);
		}
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8);
	}

}
