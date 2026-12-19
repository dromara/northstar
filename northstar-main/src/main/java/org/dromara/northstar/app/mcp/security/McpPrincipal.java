package org.dromara.northstar.app.mcp.security;

import java.util.Set;

public record McpPrincipal(String clientId, Set<McpScope> scopes, String requestId) {

	public McpPrincipal withRequestId(String value) {
		return new McpPrincipal(clientId, scopes, value);
	}

	public boolean hasScope(McpScope scope) {
		return scopes.contains(scope);
	}
}
