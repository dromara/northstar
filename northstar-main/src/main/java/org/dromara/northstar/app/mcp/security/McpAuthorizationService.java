package org.dromara.northstar.app.mcp.security;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.support.McpErrorCode;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.core.env.Environment;

@McpComponent
public class McpAuthorizationService {

	public static final String PRINCIPAL_KEY = "northstarMcpPrincipal";
	private final Environment environment;
	private final McpProperties properties;

	public McpAuthorizationService(Environment environment, McpProperties properties) {
		this.environment = environment;
		this.properties = properties;
	}

	public McpPrincipal authorize(McpSyncRequestContext context, McpScope required) {
		McpPrincipal principal = principal(context);
		if (principal == null) {
			throw new McpToolException(McpErrorCode.UNAUTHENTICATED, "缺少有效的 MCP 客户端身份");
		}
		if (required != McpScope.READ && environment.matchesProfiles("demo")) {
			throw new McpToolException(McpErrorCode.FORBIDDEN, "demo 环境禁止 MCP 写操作");
		}
		if (required == McpScope.TRADE_LIVE && !properties.isAllowLiveTrading()) {
			throw new McpToolException(McpErrorCode.LIVE_TRADING_DISABLED, "MCP 实盘交易未启用");
		}
		if (!principal.hasScope(required)) {
			throw new McpToolException(McpErrorCode.FORBIDDEN, "客户端缺少 scope: " + required.value());
		}
		if ((required == McpScope.TRADE_SIM || required == McpScope.TRADE_LIVE) && !principal.hasScope(McpScope.READ)) {
			throw new McpToolException(McpErrorCode.FORBIDDEN, "交易操作同时需要 read scope");
		}
		return principal;
	}

	public McpPrincipal principal(McpSyncRequestContext context) {
		if (context == null || context.transportContext() == null) {
			return null;
		}
		Object value = context.transportContext().get(PRINCIPAL_KEY);
		return value instanceof McpPrincipal principal ? principal : null;
	}
}
