package com.liveauction.user;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.liveauction.user.internal.AppUser;
import com.liveauction.user.internal.AppUserRepository;

/** Everything that other modules may know about users. */
@Service
public class UserService {

	private final AppUserRepository users;

	UserService(AppUserRepository users) {
		this.users = users;
	}

	/** The names of many users with one query. */
	public Map<Long, String> displayNames(Collection<Long> userIds) {
		return this.users.findAllById(userIds)
			.stream()
			.collect(Collectors.toMap(AppUser::getId, AppUser::getDisplayName));
	}

}
