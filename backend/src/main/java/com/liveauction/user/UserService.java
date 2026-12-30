package com.liveauction.user;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.liveauction.user.internal.AppUser;
import com.liveauction.user.internal.AppUserRepository;

/** Everything that other modules may know about users. */
@Service
public class UserService {

	private static final String AUCTION_HOUSE = "house@demo.invalid";

	private final AppUserRepository users;

	UserService(AppUserRepository users) {
		this.users = users;
	}

	/**
	 * The seller of our own demo auctions. It is created when it is needed for the first time. Nobody can
	 * log in with it, because no password fits to this hash.
	 */
	@Transactional
	public long auctionHouseId() {
		return this.users.findByEmail(AUCTION_HOUSE)
			.orElseGet(() -> this.users
				.save(new AppUser(AUCTION_HOUSE, "Auction house", "{bcrypt}no-login", AppUser.Role.USER)))
			.getId();
	}

	/** The names of many users with one query. */
	public Map<Long, String> displayNames(Collection<Long> userIds) {
		return this.users.findAllById(userIds)
			.stream()
			.collect(Collectors.toMap(AppUser::getId, AppUser::getDisplayName));
	}

}
