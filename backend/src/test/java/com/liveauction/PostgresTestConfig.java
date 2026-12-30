package com.liveauction;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * One real PostgreSQL for the whole test run. The container is static, so every Spring context
 * shares it and closing one context does not stop the database for the others. Testcontainers
 * removes it when the test run ends.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresTestConfig {

	private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

	static {
		POSTGRES.start();
	}

	@Bean
	DynamicPropertyRegistrar postgresProperties() {
		return registry -> {
			registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
			registry.add("spring.datasource.username", POSTGRES::getUsername);
			registry.add("spring.datasource.password", POSTGRES::getPassword);
		};
	}

}
