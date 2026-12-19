package org.dromara.northstar.app.mcp.support;

public class McpToolException extends RuntimeException {

	private static final long serialVersionUID = 1L;
	private final McpErrorCode code;

	public McpToolException(McpErrorCode code, String message) {
		super(message);
		this.code = code;
	}

	public McpToolException(McpErrorCode code, String message, Throwable cause) {
		super(message, cause);
		this.code = code;
	}

	public McpErrorCode code() {
		return code;
	}

	public static McpToolException invalidArgument(String message) {
		return new McpToolException(McpErrorCode.INVALID_ARGUMENT, message);
	}

	public static McpToolException forbidden(String message) {
		return new McpToolException(McpErrorCode.FORBIDDEN, message);
	}
}
