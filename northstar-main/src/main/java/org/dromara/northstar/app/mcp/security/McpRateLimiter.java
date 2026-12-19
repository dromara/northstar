package org.dromara.northstar.app.mcp.security;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

import org.dromara.northstar.app.mcp.config.McpComponent;

@McpComponent
public class McpRateLimiter {

	private final Map<String, Window> windows = new ConcurrentHashMap<>();
	private final LongSupplier clock;

	public McpRateLimiter() {
		this(System::currentTimeMillis);
	}

	McpRateLimiter(LongSupplier clock) {
		this.clock = clock;
	}

	public boolean tryAcquire(String key, int limit) {
		long minute = clock.getAsLong() / 60000;
		Window window = windows.compute(key, (ignored, current) -> {
			if (current == null || current.minute != minute) {
				return new Window(minute);
			}
			return current;
		});
		boolean allowed = window.increment() <= limit;
		if (windows.size() > 10000) {
			windows.entrySet().removeIf(entry -> entry.getValue().minute < minute - 2);
		}
		return allowed;
	}

	private static final class Window {
		private final long minute;
		private int count;

		private Window(long minute) {
			this.minute = minute;
		}

		private synchronized int increment() {
			return ++count;
		}
	}
}
