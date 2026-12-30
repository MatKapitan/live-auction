package com.liveauction.user.internal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Lets a MockMvc test send a request as a user, without going through the login form. */
public final class TestLogin {

	private TestLogin() {
	}

	/**
	 * Sends the token as a browser does: once as a cookie and once as a header. Do not use csrf() from
	 * spring-security-test here. It replaces the token storage inside the running application, and all
	 * tests share that application.
	 */
	public static RequestPostProcessor withCsrfToken() {
		var token = UUID.randomUUID().toString();
		return request -> {
			request.setCookies(new Cookie("XSRF-TOKEN", token));
			request.addHeader("X-XSRF-TOKEN", token);
			request.setRemoteAddr(token); // like a new visitor every time, so tests do not share a rate limit
			return request;
		};
	}

	public static RequestPostProcessor loggedInAs(long userId) {
		return user(new LoggedInUser(userId, "user-" + userId + "@example.test", "Test user", "", AppUser.Role.DEMO));
	}

}
