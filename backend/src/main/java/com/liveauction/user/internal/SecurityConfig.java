package com.liveauction.user.internal;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CsrfFilter;

import com.liveauction.ratelimit.RateLimitFilter;

import jakarta.servlet.DispatcherType;

/** Anybody may look at auctions. Everything else needs a login. */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
class SecurityConfig {

	@Bean
	SecurityFilterChain api(HttpSecurity http, Clock clock) throws Exception {
		http
			// The token travels in a cookie that JavaScript can read, and comes back in a header.
			.csrf(csrf -> csrf.spa())
			.authorizeHttpRequests(rules -> rules
				// Tomcat forwards errors to /error inside the server. Without this line, a 403 for a visitor
				// would turn into a 401 on the way.
				.dispatcherTypeMatchers(DispatcherType.ERROR)
				.permitAll()
				.requestMatchers(HttpMethod.GET, "/api/auctions/**", "/api/auth/me", "/ws", "/actuator/health")
				.permitAll()
				.requestMatchers(HttpMethod.POST, "/api/auth/demo")
				.permitAll()
				.anyRequest()
				.authenticated())
			// After the CSRF check and before the login, because hashing a password is slow on purpose.
			.addFilterAfter(new RateLimitFilter(clock), CsrfFilter.class)
			.formLogin(login -> login.loginProcessingUrl("/api/auth/login")
				.successHandler((request, response, user) -> response.setStatus(HttpStatus.NO_CONTENT.value()))
				.failureHandler((request, response, error) -> response.setStatus(HttpStatus.UNAUTHORIZED.value())))
			.logout(logout -> logout.logoutUrl("/api/auth/logout")
				.logoutSuccessHandler(
						(request, response, user) -> response.setStatus(HttpStatus.NO_CONTENT.value())))
			.exceptionHandling(
					errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
			// Spring would remember the refused page in a session, to show it after login. We have no pages.
			.requestCache(cache -> cache.disable());
		return http.build();
	}

	/** Uses bcrypt and writes the name of the algorithm in front of the hash, so it can be changed later. */
	@Bean
	PasswordEncoder passwordEncoder() {
		return PasswordEncoderFactories.createDelegatingPasswordEncoder();
	}

}
