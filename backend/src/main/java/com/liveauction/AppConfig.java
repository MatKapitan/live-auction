package com.liveauction;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

@Configuration(proxyBeanMethods = false)
@EnableResilientMethods // turns on @Retryable
class AppConfig {

	/** Every class asks this clock for the time, so tests can replace it. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

}
