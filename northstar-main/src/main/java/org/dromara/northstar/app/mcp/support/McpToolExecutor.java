package org.dromara.northstar.app.mcp.support;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.security.McpAuthorizationService;
import org.dromara.northstar.app.mcp.security.McpPrincipal;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.common.exception.NoSuchContractException;
import org.dromara.northstar.common.exception.NoSuchElementException;
import org.dromara.northstar.common.exception.TradeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.beans.factory.annotation.Qualifier;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import tools.jackson.databind.json.JsonMapper;

@McpComponent
public class McpToolExecutor {

	private static final Logger log = LoggerFactory.getLogger(McpToolExecutor.class);
	private final McpAuthorizationService authorizationService;
	private final McpAuditLogger auditLogger;
	private final JsonMapper jsonMapper;

	public McpToolExecutor(McpAuthorizationService authorizationService, McpAuditLogger auditLogger,
			@Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper) {
		this.authorizationService = authorizationService;
		this.auditLogger = auditLogger;
		this.jsonMapper = jsonMapper;
	}

	public CallToolResult execute(McpSyncRequestContext context, String tool, McpScope scope, String target,
			Callable<Object> action) {
		return execute(context, tool, () -> scope, target, action);
	}

	public CallToolResult execute(McpSyncRequestContext context, String tool, Supplier<McpScope> scopeResolver,
			String target, Callable<Object> action) {
		long started = System.nanoTime();
		McpScope resolvedScope = null;
		McpPrincipal principal = authorizationService.principal(context);
		try {
			resolvedScope = scopeResolver.get();
			principal = authorizationService.authorize(context, resolvedScope);
			Object result = action.call();
			if (result == null) {
				result = Map.of("status", "OK");
			}
			auditLogger.toolCall(principal, tool, resolvedScope, target, "SUCCESS", "-", elapsed(started));
			return result(result, false);
		} catch (Exception error) {
			McpErrorCode code = errorCode(error);
			String message = safeMessage(error, code);
			auditLogger.toolCall(principal, tool, resolvedScope, target, "FAILURE", code.name(), elapsed(started));
			if (code == McpErrorCode.INTERNAL_ERROR) {
				log.error("MCP tool {} failed, requestId={}", tool, principal == null ? "unknown" : principal.requestId(),
						error);
			}
			Map<String, Object> body = Map.of("code", code.name(), "message", message, "requestId",
					principal == null || principal.requestId().isEmpty() ? "unknown" : principal.requestId());
			return result(body, true);
		}
	}

	private long elapsed(long started) {
		return (System.nanoTime() - started) / 1_000_000;
	}

	private CallToolResult result(Object value, boolean error) {
		return CallToolResult.builder()
				.structuredContent(value)
				.addTextContent(jsonMapper.writeValueAsString(value))
				.isError(error)
				.build();
	}

	private McpErrorCode errorCode(Exception error) {
		if (error instanceof McpToolException mcpError) {
			return mcpError.code();
		}
		if (error instanceof NoSuchContractException) {
			return McpErrorCode.INVALID_ARGUMENT;
		}
		if (error instanceof NoSuchElementException || error instanceof java.util.NoSuchElementException) {
			return McpErrorCode.NOT_FOUND;
		}
		if (error instanceof IllegalArgumentException) {
			return McpErrorCode.INVALID_ARGUMENT;
		}
		if (error instanceof IllegalStateException || error instanceof TradeException) {
			return McpErrorCode.OPERATION_FAILED;
		}
		return McpErrorCode.INTERNAL_ERROR;
	}

	private String safeMessage(Exception error, McpErrorCode code) {
		if (code == McpErrorCode.INTERNAL_ERROR) {
			return "MCP 工具执行失败，请根据 requestId 查询服务端日志";
		}
		String message = error.getMessage() == null ? code.name() : error.getMessage();
		message = message.replaceAll("(?i)(Bearer\\s+)[A-Za-z0-9._~+/-]+", "$1***");
		message = message.replaceAll("(?i)(password|token|secret)(\\s*[=:]\\s*)\\S+", "$1$2***");
		return message.length() <= 500 ? message : message.substring(0, 500);
	}
}
