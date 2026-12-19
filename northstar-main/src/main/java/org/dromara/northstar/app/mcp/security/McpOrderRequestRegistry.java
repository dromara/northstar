package org.dromara.northstar.app.mcp.security;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.support.McpErrorCode;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;

import tools.jackson.databind.json.JsonMapper;

@McpComponent
public class McpOrderRequestRegistry {

	private static final long TTL_MILLIS = TimeUnit.DAYS.toMillis(1);
	private final Map<RequestKey, RequestEntry> requests = new ConcurrentHashMap<>();
	private final JsonMapper jsonMapper;
	private final LongSupplier clock;

	@Autowired
	public McpOrderRequestRegistry(@Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper) {
		this(jsonMapper, System::currentTimeMillis);
	}

	McpOrderRequestRegistry(JsonMapper jsonMapper, LongSupplier clock) {
		this.jsonMapper = jsonMapper;
		this.clock = clock;
	}

	public Object execute(String clientId, String originOrderId, Object arguments, Callable<Object> action) throws Exception {
		cleanup();
		RequestKey key = new RequestKey(clientId, originOrderId);
		String fingerprint = fingerprint(arguments);
		CompletableFuture<Object> future = new CompletableFuture<>();
		RequestEntry candidate = new RequestEntry(fingerprint, future, clock.getAsLong());
		RequestEntry existing = requests.putIfAbsent(key, candidate);
		if (existing != null) {
			if (!existing.fingerprint().equals(fingerprint)) {
				throw new McpToolException(McpErrorCode.REQUEST_ID_CONFLICT,
						"originOrderId 已用于不同的订单请求");
			}
			return waitForResult(existing.future());
		}
		try {
			Object result = action.call();
			future.complete(result);
			return result;
		} catch (Exception | Error error) {
			requests.remove(key, candidate);
			future.completeExceptionally(error);
			throw error;
		}
	}

	private Object waitForResult(CompletableFuture<Object> future) throws Exception {
		try {
			return future.get();
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw e;
		} catch (ExecutionException e) {
			Throwable cause = e.getCause();
			if (cause instanceof Exception exception) {
				throw exception;
			}
			if (cause instanceof Error error) {
				throw error;
			}
			throw e;
		}
	}

	private String fingerprint(Object arguments) {
		try {
			byte[] json = jsonMapper.writeValueAsBytes(arguments);
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private void cleanup() {
		long threshold = clock.getAsLong() - TTL_MILLIS;
		requests.entrySet().removeIf(entry -> entry.getValue().createdAt() < threshold);
		if (requests.size() >= 10000) {
			throw new McpToolException(McpErrorCode.RATE_LIMITED, "订单请求缓存已满，请稍后重试");
		}
	}

	private record RequestKey(String clientId, String originOrderId) {
	}

	private record RequestEntry(String fingerprint, CompletableFuture<Object> future, long createdAt) {
	}
}
