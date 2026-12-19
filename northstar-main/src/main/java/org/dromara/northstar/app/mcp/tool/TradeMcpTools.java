package org.dromara.northstar.app.mcp.tool;

import java.util.NoSuchElementException;

import org.dromara.northstar.account.AccountManager;
import org.dromara.northstar.account.TradeAccount;
import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpAcceptedResult;
import org.dromara.northstar.app.mcp.model.McpCancelOrderRequest;
import org.dromara.northstar.app.mcp.model.McpLineTraderCommand;
import org.dromara.northstar.app.mcp.model.McpOrderPreview;
import org.dromara.northstar.app.mcp.model.McpOrderRequest;
import org.dromara.northstar.app.mcp.security.McpAuthorizationService;
import org.dromara.northstar.app.mcp.security.McpConfirmationService;
import org.dromara.northstar.app.mcp.security.McpOrderRequestRegistry;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.service.TradeService;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.exception.NoSuchGatewayException;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.LineTraderDTO;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.util.StringUtils;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class TradeMcpTools {

	private final TradeService tradeService;
	private final AccountManager accountManager;
	private final MarketCenter marketCenter;
	private final McpToolExecutor executor;
	private final McpAuthorizationService authorizationService;
	private final McpConfirmationService confirmationService;
	private final McpOrderRequestRegistry orderRequestRegistry;

	public TradeMcpTools(TradeService tradeService, AccountManager accountManager, MarketCenter marketCenter,
			McpToolExecutor executor, McpAuthorizationService authorizationService,
			McpConfirmationService confirmationService, McpOrderRequestRegistry orderRequestRegistry) {
		this.tradeService = tradeService;
		this.accountManager = accountManager;
		this.marketCenter = marketCenter;
		this.executor = executor;
		this.authorizationService = authorizationService;
		this.confirmationService = confirmationService;
		this.orderRequestRegistry = orderRequestRegistry;
	}

	@McpTool(name = "northstar_trade_prepare_order", description = "预检订单并获取绑定订单参数的一次性确认 token",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = true))
	public CallToolResult prepareOrder(McpSyncRequestContext context,
			@McpToolParam(description = "订单参数，originOrderId 必填且用于防重") McpOrderRequest order) {
		return executor.execute(context, "northstar_trade_prepare_order", () -> tradeScope(order), target(order), () -> {
			TradeAccount account = account(order == null ? null : order.gatewayId());
			contractAndValidate(order);
			String token = confirmationService.issue(authorizationService.principal(context),
					"northstar_trade_submit_order", order);
			McpScope scope = channel(account) == ChannelType.SIM ? McpScope.TRADE_SIM : McpScope.TRADE_LIVE;
			return new McpOrderPreview(order, channel(account), scope.value(), token);
		});
	}

	@McpTool(name = "northstar_trade_submit_order", description = "提交订单；非 SIM 订单需要预确认 token 和实盘权限",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult submitOrder(McpSyncRequestContext context,
			@McpToolParam(description = "订单参数，必须与预确认内容一致") McpOrderRequest order,
			@McpToolParam(required = false, description = "非 SIM 订单必填，SIM 订单可选的预确认 token") String confirmationToken) {
		return executor.execute(context, "northstar_trade_submit_order", () -> tradeScope(order), target(order), () -> {
			TradeAccount account = account(order.gatewayId());
			Contract contract = contractAndValidate(order);
			var principal = authorizationService.principal(context);
			return orderRequestRegistry.execute(principal.clientId(), order.originOrderId(), order, () -> {
				if (channel(account) == ChannelType.SIM) {
					if (StringUtils.hasText(confirmationToken)) {
						confirmationService.consume(principal, "northstar_trade_submit_order", order, confirmationToken);
					}
				} else {
					confirmationService.consume(principal, "northstar_trade_submit_order", order, confirmationToken);
				}
				tradeService.submitOrder(order.toSubmitOrderReq(contract));
				return McpAcceptedResult.accepted(order.originOrderId());
			});
		});
	}

	@McpTool(name = "northstar_trade_cancel_order", description = "按本地订单号撤销挂单，重复撤单具有幂等语义",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, idempotentHint = true, openWorldHint = true))
	public CallToolResult cancelOrder(McpSyncRequestContext context,
			@McpToolParam(description = "撤单参数") McpCancelOrderRequest cancelReq) {
		return executor.execute(context, "northstar_trade_cancel_order", () -> cancelScope(cancelReq),
				cancelReq == null ? "unknown" : cancelReq.gatewayId(), () -> {
					if (cancelReq == null) {
						throw McpToolException.invalidArgument("cancelReq 不能为空");
					}
					McpValidation.requireText(cancelReq.gatewayId(), "gatewayId");
					McpValidation.requireText(cancelReq.originOrderId(), "originOrderId");
					tradeService.cancelOrder(cancelReq.toCancelOrderReq());
					return McpAcceptedResult.accepted(cancelReq.originOrderId());
				});
	}

	@McpTool(name = "northstar_trade_plan_save", description = "创建或修改画线交易计划；仅允许修改由 MCP 创建的计划",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult savePlan(McpSyncRequestContext context,
			@McpToolParam(description = "画线交易计划") McpLineTraderCommand lineTrader) {
		return executor.execute(context, "northstar_trade_plan_save", () -> savePlanScope(lineTrader),
				lineTrader == null || lineTrader.id() == null ? "unknown" : lineTrader.id(), () -> {
					if (lineTrader == null) {
						throw McpToolException.invalidArgument("lineTrader 不能为空");
					}
					LineTraderDTO model = lineTrader.toLineTraderDTO();
					model.setId(McpValidation.requireText(model.getId(), "id"));
					McpValidation.requireText(model.getAccountGatewayId(), "accountGatewayId");
					McpValidation.requireText(model.getContractId(), "contractId");
					McpValidation.positiveFinite(model.getVolume(), "volume", false);
					assertMcpModificationAllowed(model.getId());
					tradeService.saveLineTraderFromMcp(model);
					return null;
				});
	}

	@McpTool(name = "northstar_trade_plan_remove", description = "删除由 MCP 创建的画线交易计划",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult removePlan(McpSyncRequestContext context,
			@McpToolParam(description = "计划 ID") String id,
			@McpToolParam(description = "所属交易网关 ID") String gatewayId) {
		return executor.execute(context, "northstar_trade_plan_remove", () -> removePlanScope(id, gatewayId), id, () -> {
			String normalizedId = McpValidation.requireText(id, "id");
			String normalizedGatewayId = McpValidation.requireText(gatewayId, "gatewayId");
			LineTraderDTO existing = requirePlan(normalizedId);
			if (!normalizedGatewayId.equals(existing.getAccountGatewayId())) {
				throw new NoSuchElementException("交易计划不存在: " + normalizedId);
			}
			assertMcpModificationAllowed(normalizedId);
			tradeService.removeLineTraderFromMcp(normalizedId);
			return null;
		});
	}

	private McpScope savePlanScope(McpLineTraderCommand lineTrader) {
		if (lineTrader == null) {
			return McpScope.WRITE;
		}
		LineTraderDTO existing = tradeService.getLineTrader(lineTrader.id());
		return tradeScope(existing == null ? lineTrader.accountGatewayId() : existing.getAccountGatewayId());
	}

	private McpScope removePlanScope(String id, String gatewayId) {
		LineTraderDTO existing = tradeService.getLineTrader(id);
		return tradeScope(existing == null ? gatewayId : existing.getAccountGatewayId());
	}

	private LineTraderDTO requirePlan(String id) {
		LineTraderDTO existing = tradeService.getLineTrader(id);
		if (existing == null) {
			throw new NoSuchElementException("交易计划不存在: " + id);
		}
		return existing;
	}

	private void assertMcpModificationAllowed(String id) {
		if (tradeService.getLineTrader(id) != null && !tradeService.isMcpCreatedLineTrader(id)) {
			throw McpToolException.forbidden("MCP 仅允许修改由 MCP 创建的交易计划");
		}
	}

	private Contract contractAndValidate(McpOrderRequest order) {
		if (order == null) {
			throw McpToolException.invalidArgument("order 不能为空");
		}
		McpValidation.requireText(order.contractId(), "contractId");
		IContract contract = marketCenter.getContract(Identifier.of(order.contractId()));
		Contract coreContract = contract == null ? null : contract.contract();
		order.validate(coreContract);
		return coreContract;
	}

	private McpScope tradeScope(McpOrderRequest order) {
		if (order == null) {
			throw McpToolException.invalidArgument("order 不能为空");
		}
		return tradeScope(order.gatewayId());
	}

	private McpScope cancelScope(McpCancelOrderRequest cancelReq) {
		if (cancelReq == null) {
			throw McpToolException.invalidArgument("cancelReq 不能为空");
		}
		return tradeScope(cancelReq.gatewayId());
	}

	private McpScope tradeScope(String gatewayId) {
		return channel(account(gatewayId)) == ChannelType.SIM ? McpScope.TRADE_SIM : McpScope.TRADE_LIVE;
	}

	private TradeAccount account(String gatewayId) {
		McpValidation.requireText(gatewayId, "gatewayId");
		TradeAccount account = accountManager.get(Identifier.of(gatewayId));
		if (account == null) {
			throw new NoSuchGatewayException(gatewayId);
		}
		return account;
	}

	private ChannelType channel(TradeAccount account) {
		return account.getTradeGateway().getDescription().getChannelType();
	}

	private String target(McpOrderRequest order) {
		return order == null ? "unknown" : order.gatewayId() + "/" + order.contractId();
	}
}
