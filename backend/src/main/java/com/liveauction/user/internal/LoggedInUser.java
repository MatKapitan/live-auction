package com.liveauction.user.internal;

import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

/**
 * What Spring Security remembers about a user after login. It is stored in the session, so it holds
 * only what every request needs. The parent class removes the password hash after the login.
 */
public class LoggedInUser extends User {

	private static final long serialVersionUID = 1;

	private final long id;

	private final String displayName;

	private final String role;

	public LoggedInUser(long id, String email, String displayName, String passwordHash, AppUser.Role role) {
		super(email, passwordHash, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		this.id = id;
		this.displayName = displayName;
		this.role = role.name();
	}

	public long getId() {
		return this.id;
	}

	public String getDisplayName() {
		return this.displayName;
	}

	public String getRole() {
		return this.role;
	}

}
