package com.liveauction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

class ApiErrorsTest {

	private final MockMvcTester mvc = MockMvcTester
		.create(MockMvcBuilders.standaloneSetup(new BusyController()).setControllerAdvice(new ApiErrors()).build());

	@Test
	void tellsTheBidderToTryAgainWhenEveryRetryLost() {
		var response = mvc.get().uri("/busy").exchange();

		assertThat(response).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(response).bodyJson()
			.extractingPath("$.detail")
			.isEqualTo("The auction is very busy, try again");
	}

	@RestController
	static class BusyController {

		@GetMapping("/busy")
		void busy() {
			throw new OptimisticLockingFailureException("lost every time");
		}

	}

}
