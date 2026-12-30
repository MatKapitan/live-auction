package com.liveauction.user;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.liveauction.user.internal.LoggedInUser;

/** The user who sent the current request. The id comes from the session, never from the request itself. */
@Component
public class CurrentUser {

	public long id() {
		var authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication != null && authentication.getPrincipal() instanceof LoggedInUser user) {
			return user.getId();
		}
		throw new IllegalStateException("Nobody is logged in. Is this address missing in SecurityConfig?");
	}

}
