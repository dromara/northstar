package org.dromara.northstar.app.mcp.support;

import java.util.LinkedHashMap;
import java.util.Map;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.security.McpPrincipal;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;

import tools.jackson.databind.json.JsonMapper;

@McpComponent
public class McpAuditLogger {

	private static final Logger AUDIT = LoggerFactory.getLogger("MCP_AUDIT");
	private final JsonMapper jsonMapper;

	public McpAuditLogger(@Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public void toolCall(McpPrincipal principal, String tool, McpScope scope, String target, String outcome,
			String errorCode, long elapsedMillis) {
		Map<String, Object> event = new LinkedHashMap<>();
		event.put("requestId", principal == null ? "unknown" : principal.requestId());
		event.put("clientId", principal == null ? "unknown" : principal.clientId());
		event.put("tool", tool);
		event.put("scope", scope == null ? null : scope.name());
		event.put("target", target);
		event.put("outcome", outcome);
		event.put("errorCode", errorCode);
		event.put("elapsedMs", elapsedMillis);
		AUDIT.info("{}", jsonMapper.writeValueAsString(event));
	}

	public void authenticationFailure(String remoteAddress, String reason, String requestId) {
		Map<String, Object> event = new LinkedHashMap<>();
		event.put("requestId", requestId);
		event.put("remoteAddress", remoteAddress);
		event.put("outcome", "AUTHENTICATION_FAILED");
		event.put("reason", reason);
		AUDIT.warn("{}", jsonMapper.writeValueAsString(event));
	}
}
