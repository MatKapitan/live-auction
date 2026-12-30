package com.liveauction;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * A test against the whole application and a real PostgreSQL. All tests with this annotation share
 * one running application, so only the first one pays for the start.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
// Tests start the scheduled jobs themselves.
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = { "app.scheduling.enabled=false", "app.demo.nightly-reset=true" })
@AutoConfigureMockMvc
@Import({ PostgresTestConfig.class, TestClockConfig.class, TestData.class, OneWinnerCheck.class })
public @interface IntegrationTest {

}
