package org.dromara.northstar.app.mcp.model;

public record McpAcceptedResult(String originOrderId, String status) {

	public static McpAcceptedResult accepted(String originOrderId) {
		return new McpAcceptedResult(originOrderId, "ACCEPTED");
	}
}
