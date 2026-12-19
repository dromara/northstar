package org.dromara.northstar.app.mcp.tool;

import org.dromara.northstar.account.AccountManager;
import org.dromara.northstar.account.TradeAccount;
import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpAccountView;
import org.dromara.northstar.app.mcp.model.McpPage;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.service.TradeService;
import org.dromara.northstar.common.exception.NoSuchGatewayException;
import org.dromara.northstar.common.model.Identifier;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class AccountMcpTools {

	private final AccountManager accountManager;
	private final TradeService tradeService;
	private final McpToolExecutor executor;

	public AccountMcpTools(AccountManager accountManager, TradeService tradeService, McpToolExecutor executor) {
		this.accountManager = accountManager;
		this.tradeService = tradeService;
		this.executor = executor;
	}

	@McpTool(name = "northstar_account_get", description = "查询交易账户资金、持仓和挂单摘要",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult account(McpSyncRequestContext context,
			@McpToolParam(description = "交易网关 ID") String gatewayId) {
		return executor.execute(context, "northstar_account_get", McpScope.READ, gatewayId,
				() -> McpAccountView.from(account(gatewayId)));
	}

	@McpTool(name = "northstar_trade_deals", description = "查询账户开平成交记录，最新记录优先",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult deals(McpSyncRequestContext context,
			@McpToolParam(description = "交易网关 ID") String gatewayId,
			@McpToolParam(required = false, description = "返回条数，默认 100，最大 500") Integer limit) {
		return executor.execute(context, "northstar_trade_deals", McpScope.READ, gatewayId, () -> {
			McpValidation.requireText(gatewayId, "gatewayId");
			int size = McpValidation.limit(limit, 500, 100);
			var records = tradeService.getDealRecords(gatewayId).stream()
					.sorted((left, right) -> Long.compare(right.getCloseTimestamp(), left.getCloseTimestamp()))
					.toList();
			return McpPage.of(records, size);
		});
	}

	@McpTool(name = "northstar_trade_plan_list", description = "查询账户的画线交易计划",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult plans(McpSyncRequestContext context,
			@McpToolParam(description = "交易网关 ID") String gatewayId,
			@McpToolParam(required = false, description = "完整合约 ID，可为空") String contractId) {
		return executor.execute(context, "northstar_trade_plan_list", McpScope.READ, gatewayId,
				() -> tradeService.getLineTraders(McpValidation.requireText(gatewayId, "gatewayId"), contractId));
	}

	private TradeAccount account(String gatewayId) {
		McpValidation.requireText(gatewayId, "gatewayId");
		TradeAccount account = accountManager.get(Identifier.of(gatewayId));
		if (account == null) {
			throw new NoSuchGatewayException(gatewayId);
		}
		return account;
	}
}
