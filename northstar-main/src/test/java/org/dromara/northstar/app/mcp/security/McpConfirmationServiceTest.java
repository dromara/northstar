package org.dromara.northstar.app.mcp.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class McpConfirmationServiceTest {

	private AtomicLong clock;
	private McpConfirmationService service;
	private McpPrincipal principal;

	@BeforeEach
	void setUp() {
		clock = new AtomicLong(1000);
		McpProperties properties = new McpProperties();
		properties.setConfirmationTtl(Duration.ofSeconds(60));
		service = new McpConfirmationService(properties, new JsonMapper(), clock::get);
		principal = new McpPrincipal("agent", Set.of(McpScope.READ), "req");
	}

	@Test
	void confirmationIsSingleUseAndBoundToArguments() {
		String token = service.issue(principal, "tool", java.util.Map.of("id", 1));
		assertThatThrownBy(() -> service.consume(principal, "tool", java.util.Map.of("id", 2), token))
				.isInstanceOf(McpToolException.class);
		assertThatCode(() -> service.consume(principal, "tool", java.util.Map.of("id", 1), token))
				.doesNotThrowAnyException();
		assertThatThrownBy(() -> service.consume(principal, "tool", java.util.Map.of("id", 1), token))
				.isInstanceOf(McpToolException.class);
	}

	@Test
	void confirmationExpiresAndCannotCrossClient() {
		String token = service.issue(principal, "tool", "value");
		assertThatThrownBy(() -> service.consume(new McpPrincipal("other", Set.of(), "req2"), "tool", "value", token))
				.isInstanceOf(McpToolException.class);
		clock.addAndGet(60001);
		assertThatThrownBy(() -> service.consume(principal, "tool", "value", token))
				.isInstanceOf(McpToolException.class).hasMessageContaining("无效");
	}

	@Test
	void concurrentConsumptionAllowsOnlyOneCaller() throws Exception {
		String token = service.issue(principal, "tool", "value");
		var ready = new java.util.concurrent.CountDownLatch(2);
		var start = new java.util.concurrent.CountDownLatch(1);
		var successes = new java.util.concurrent.atomic.AtomicInteger();
		var failures = new java.util.concurrent.atomic.AtomicInteger();
		Runnable task = () -> {
			ready.countDown();
			try {
				start.await();
				service.consume(principal, "tool", "value", token);
				successes.incrementAndGet();
			} catch (McpToolException e) {
				failures.incrementAndGet();
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			}
		};
		Thread first = new Thread(task);
		Thread second = new Thread(task);
		first.start();
		second.start();
		ready.await();
		start.countDown();
		first.join();
		second.join();
		org.assertj.core.api.Assertions.assertThat(successes).hasValue(1);
		org.assertj.core.api.Assertions.assertThat(failures).hasValue(1);
	}
}
