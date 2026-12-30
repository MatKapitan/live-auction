package com.liveauction.ratelimit;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.function.Function;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Stops anybody from flooding the public demo. It is a filter and not part of a controller, because
 * Spring Security handles the login before any controller. The counters are in memory, so each app
 * copy counts for itself.
 */
public class RateLimitFilter extends OncePerRequestFilter {

	private final List<Rule> rules;

	/** @param key whose limit it is, or null if this request does not count */
	private record Rule(RequestMatcher requests, Function<HttpServletRequest, String> key, RateLimit limit) {
	}

	public RateLimitFilter(Clock clock) {
		this.rules = List.of(
				new Rule(post("/api/auctions/{id}/bids"), request -> user(),
						new RateLimit(10, Duration.ofSeconds(1), clock)),
				// Users are free here, so these three count the address and not the user.
				new Rule(post("/api/auth/login"), HttpServletRequest::getRemoteAddr,
						new RateLimit(20, Duration.ofSeconds(6), clock)),
				new Rule(post("/api/auth/demo"), HttpServletRequest::getRemoteAddr,
						new RateLimit(10, Duration.ofMinutes(1), clock)),
				new Rule(post("/api/auctions"), HttpServletRequest::getRemoteAddr,
						new RateLimit(5, Duration.ofMinutes(10), clock)));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		for (var rule : this.rules) {
			if (rule.requests().matches(request)) {
				var key = rule.key().apply(request);
				var wait = key == null ? Duration.ZERO : rule.limit().tryAcquire(key);
				if (wait.isPositive()) {
					refuse(response, wait);
					return;
				}
			}
		}
		chain.doFilter(request, response);
	}

	private static void refuse(HttpServletResponse response, Duration wait) throws IOException {
		response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
		response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(wait.plusMillis(999).toSeconds()));
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.getWriter().write("""
				{"status": 429, "title": "Too Many Requests", "detail": "Too many requests, wait a moment"}""");
	}

	/** Visitors without a login get a 401 later, so they do not need a limit. */
	private static String user() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		return authentication == null ? null : authentication.getName();
	}

	private static RequestMatcher post(String path) {
		return PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, path);
	}

}
