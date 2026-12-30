package com.liveauction.user.internal;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates throwaway users, so visitors can bid without registering. */
@Component
class DemoUsers {

	private final AppUserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final SecureRandom random = new SecureRandom();

	DemoUsers(AppUserRepository users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
	}

	/** The password is shown once, to the visitor's browser. Only its hash is stored. */
	record DemoLogin(String username, String password) {
	}

	@Transactional
	public DemoLogin create() {
		var username = "demo-" + UUID.randomUUID() + "@demo.invalid";
		var password = randomPassword();
		var user = this.users
			.save(new AppUser(username, "Demo bidder", this.passwordEncoder.encode(password), AppUser.Role.DEMO));
		user.rename("Demo bidder " + user.getId()); // saved at the end of the transaction, without save()
		return new DemoLogin(username, password);
	}

	private String randomPassword() {
		var bytes = new byte[24];
		this.random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

}
