package com.liveauction.user.internal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login and logout themselves are handled by Spring Security, see {@link SecurityConfig}. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

	private final DemoUsers demoUsers;

	AuthController(DemoUsers demoUsers) {
		this.demoUsers = demoUsers;
	}

	@PostMapping("/demo")
	@ResponseStatus(HttpStatus.CREATED)
	DemoUsers.DemoLogin demo() {
		return this.demoUsers.create();
	}

	/**
	 * Who is logged in: the user, or 204 if nobody is. The browser also calls this at the start and after
	 * logout, because it then has no CSRF token. Spring sends a new token cookie with every such answer.
	 */
	@GetMapping("/me")
	ResponseEntity<Me> me(@AuthenticationPrincipal LoggedInUser user) {
		if (user == null) {
			return ResponseEntity.noContent().build();
		}
		return ResponseEntity.ok(new Me(user.getId(), user.getDisplayName(), user.getRole()));
	}

	record Me(long id, String displayName, String role) {
	}

}
