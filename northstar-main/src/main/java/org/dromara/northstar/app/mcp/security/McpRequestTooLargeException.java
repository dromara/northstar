package org.dromara.northstar.app.mcp.security;

import java.io.IOException;

public class McpRequestTooLargeException extends IOException {

	private static final long serialVersionUID = 1L;

	public McpRequestTooLargeException() {
		super("MCP request body exceeds configured limit");
	}
}
