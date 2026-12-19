package org.dromara.northstar.app.mcp.model;

import java.util.List;

public record McpPage<T>(List<T> items, int total, boolean truncated) {

	public static <T> McpPage<T> of(List<T> values, int limit) {
		return new McpPage<>(values.stream().limit(limit).toList(), values.size(), values.size() > limit);
	}
}
