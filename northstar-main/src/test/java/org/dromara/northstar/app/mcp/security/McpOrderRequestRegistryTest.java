package org.dromara.northstar.app.mcp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import org.dromara.northstar.app.mcp.support.McpErrorCode;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class McpOrderRequestRegistryTest {

	private AtomicLong clock;
	private McpOrderRequestRegistry registry;

	@BeforeEach
	void setUp() {
		clock = new AtomicLong(1000);
		registry = new McpOrderRequestRegistry(new JsonMapper(), clock::get);
	}

	@Test
	void duplicateRequestReturnsFirstResultWithoutExecutingAgain() throws Exception {
		AtomicInteger calls = new AtomicInteger();
		Map<String, Object> order = Map.of("id", 1);
		Object first = registry.execute("agent", "order-1", order, () -> {
			calls.incrementAndGet();
			return "ACCEPTED";
		});
		Object second = registry.execute("agent", "order-1", order, () -> {
			calls.incrementAndGet();
			return "DUPLICATE";
		});
		assertThat(first).isEqualTo("ACCEPTED");
		assertThat(second).isEqualTo("ACCEPTED");
		assertThat(calls).hasValue(1);
		assertThatThrownBy(() -> registry.execute("agent", "order-1", Map.of("id", 2), () -> "CONFLICT"))
				.isInstanceOf(McpToolException.class).extracting("code").isEqualTo(McpErrorCode.REQUEST_ID_CONFLICT);
	}

	@Test
	void failedRequestCanBeRetriedAndOldEntriesExpire() throws Exception {
		AtomicInteger calls = new AtomicInteger();
		Map<String, Object> order = Map.of("id", 1);
		assertThatThrownBy(() -> registry.execute("agent", "order-1", order, () -> {
			calls.incrementAndGet();
			throw new IllegalStateException("failed");
		})).isInstanceOf(IllegalStateException.class);
		assertThat(registry.execute("agent", "order-1", order, () -> {
			calls.incrementAndGet();
			return "ACCEPTED";
		})).isEqualTo("ACCEPTED");
		clock.addAndGet(java.util.concurrent.TimeUnit.DAYS.toMillis(2));
		assertThat(registry.execute("agent", "order-1", order, () -> {
			calls.incrementAndGet();
			return "NEW";
		})).isEqualTo("NEW");
		assertThat(calls).hasValue(3);
	}

	@Test
	void concurrentDuplicatesExecuteOnlyOnce() throws Exception {
		AtomicInteger calls = new AtomicInteger();
		Map<String, Object> order = Map.of("id", 1);
		var actionStarted = new java.util.concurrent.CountDownLatch(1);
		try (var executor = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor()) {
			var first = executor.submit(() -> registry.execute("agent", "order-1", order, () -> {
				calls.incrementAndGet();
				actionStarted.countDown();
				Thread.sleep(50);
				return "ACCEPTED";
			}));
			var second = executor.submit(() -> {
				actionStarted.await();
				return registry.execute("agent", "order-1", order, () -> {
					calls.incrementAndGet();
					return "DUPLICATE";
				});
			});
			assertThat(first.get()).isEqualTo("ACCEPTED");
			assertThat(second.get()).isEqualTo("ACCEPTED");
		}
		assertThat(calls).hasValue(1);
	}
}
