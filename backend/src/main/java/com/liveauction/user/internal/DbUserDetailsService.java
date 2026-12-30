package com.liveauction.user.internal;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Component;

/** Spring Security asks this class for the user, and then compares the passwords itself. */
@Component
class DbUserDetailsService implements UserDetailsService {

	private final AppUserRepository users;

	DbUserDetailsService(AppUserRepository users) {
		this.users = users;
	}

	@Override
	public UserDetails loadUserByUsername(String email) {
		return this.users.findByEmail(email)
			.map(user -> new LoggedInUser(user.getId(), user.getEmail(), user.getDisplayName(),
					user.getPasswordHash(), user.getRole()))
			.orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
	}

}
