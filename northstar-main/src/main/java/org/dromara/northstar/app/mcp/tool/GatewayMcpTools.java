package org.dromara.northstar.app.mcp.tool;

import org.dromara.northstar.account.GatewayManager;
import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpGatewayView;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.service.GatewayService;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.exception.NoSuchGatewayException;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.gateway.Gateway;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class GatewayMcpTools {

	private final GatewayService gatewayService;
	private final GatewayManager gatewayManager;
	private final McpToolExecutor executor;

	public GatewayMcpTools(GatewayService gatewayService, GatewayManager gatewayManager, McpToolExecutor executor) {
		this.gatewayService = gatewayService;
		this.gatewayManager = gatewayManager;
		this.executor = executor;
	}

	@McpTool(name = "northstar_gateway_list", description = "查询网关状态和脱敏配置；网关配置仅能通过人工维护",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult list(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_gateway_list", McpScope.READ, "gateways",
				() -> gatewayService.findAllGateway().stream().map(McpGatewayView::from).toList());
	}

	@McpTool(name = "northstar_gateway_connect", description = "连接指定网关",
			annotations = @McpTool.McpAnnotations(idempotentHint = true))
	public CallToolResult connect(McpSyncRequestContext context,
			@McpToolParam(description = "网关 ID") String gatewayId) {
		return executor.execute(context, "northstar_gateway_connect", McpScope.WRITE, gatewayId, () -> {
			gatewayService.connect(McpValidation.requireText(gatewayId, "gatewayId"));
			return null;
		});
	}

	@McpTool(name = "northstar_gateway_disconnect", description = "断开指定网关",
			annotations = @McpTool.McpAnnotations(idempotentHint = true))
	public CallToolResult disconnect(McpSyncRequestContext context,
			@McpToolParam(description = "网关 ID") String gatewayId) {
		return executor.execute(context, "northstar_gateway_disconnect", McpScope.WRITE, gatewayId, () -> {
			gatewayService.disconnect(McpValidation.requireText(gatewayId, "gatewayId"));
			return null;
		});
	}

	@McpTool(name = "northstar_sim_money_io", description = "SIM 模拟账户出入金，正数入金、负数出金",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult moneyIO(McpSyncRequestContext context,
			@McpToolParam(description = "SIM 交易网关 ID") String gatewayId,
			@McpToolParam(description = "出入金金额") Integer amount) {
		return executor.execute(context, "northstar_sim_money_io", () -> tradeScope(gatewayId), gatewayId, () -> {
			if (amount == null || amount == 0) {
				throw McpToolException.invalidArgument("amount 必须是非零整数");
			}
			return gatewayService.moneyIO(gatewayId, amount);
		});
	}

	private McpScope tradeScope(String gatewayId) {
		McpValidation.requireText(gatewayId, "gatewayId");
		Gateway gateway = gatewayManager.get(Identifier.of(gatewayId));
		if (gateway == null) {
			throw new NoSuchGatewayException(gatewayId);
		}
		if (gateway.getDescription().getChannelType() != ChannelType.SIM) {
			throw new McpToolException(org.dromara.northstar.app.mcp.support.McpErrorCode.FORBIDDEN,
					"该工具仅允许 SIM 网关");
		}
		return McpScope.TRADE_SIM;
	}
}
