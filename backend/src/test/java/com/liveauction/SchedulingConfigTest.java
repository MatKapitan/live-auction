package com.liveauction;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import static org.assertj.core.api.Assertions.assertThat;

class SchedulingConfigTest {

	/**
	 * The WebSocket part of Spring brings its own scheduler, for the signs of life to the browsers. A job
	 * that waits for the database must not block those, or all browsers believe that the server is gone.
	 */
	@Test
	void jobsDoNotUseTheThreadsOfTheLiveConnections() {
		new ApplicationContextRunner()
			.withConfiguration(AutoConfigurations.of(TaskSchedulingAutoConfiguration.class))
			.withBean("messageBrokerTaskScheduler", ThreadPoolTaskScheduler.class, () -> {
				var scheduler = new ThreadPoolTaskScheduler();
				scheduler.setThreadNamePrefix("MessageBroker-");
				return scheduler;
			})
			.withUserConfiguration(SchedulingConfig.class)
			.withBean(Job.class)
			.run(context -> assertThat(context.getBean(Job.class).thread.get(5, TimeUnit.SECONDS))
				.startsWith("scheduling-"));
	}

	static class Job {

		final CompletableFuture<String> thread = new CompletableFuture<>();

		@Scheduled(fixedDelay = 1000)
		void run() {
			this.thread.complete(Thread.currentThread().getName());
		}

	}

}
