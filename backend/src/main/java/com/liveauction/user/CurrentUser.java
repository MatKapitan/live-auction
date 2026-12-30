package com.liveauction.user;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** The user who sent the current request. There is no login yet, so this is always the same test user. */
@Component
public class CurrentUser {

	private final JdbcClient jdbc;

	CurrentUser(JdbcClient jdbc) {
		this.jdbc = jdbc;
	}

	public long id() {
		this.jdbc.sql("""
				INSERT INTO users (email, display_name, password_hash, role)
				VALUES ('test@example.test', 'Test user', 'nobody can log in', 'USER')
				ON CONFLICT (email) DO NOTHING
				""").update();
		return this.jdbc.sql("SELECT id FROM users WHERE email = 'test@example.test'").query(Long.class).single();
	}

}
