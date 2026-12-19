package org.dromara.northstar.app.mcp.security;

import java.util.Arrays;

public enum McpScope {
	READ("read"),
	WRITE("write"),
	TRADE_SIM("trade:sim"),
	TRADE_LIVE("trade:live");

	private final String value;

	McpScope(String value) {
		this.value = value;
	}

	public String value() {
		return value;
	}

	public static McpScope fromValue(String value) {
		return Arrays.stream(values())
				.filter(scope -> scope.value.equals(value))
				.findFirst()
				.orElseThrow(() -> new IllegalStateException("未知 MCP scope: " + value));
	}
}
