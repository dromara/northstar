package org.dromara.northstar.app.mcp.model;

import java.math.BigDecimal;

import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.common.constant.TradeOperation;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.core.SubmitOrderReq;
import org.springframework.ai.mcp.annotation.McpToolParam;

public record McpOrderRequest(String gatewayId, String originOrderId, String contractId, double volume, double price,
		TradeOperation action, @McpToolParam(required = false) double takeProfit,
		@McpToolParam(required = false) double stopLoss) {

	public void validate(Contract contract) {
		McpValidation.requireText(gatewayId, "gatewayId");
		McpValidation.requireText(contractId, "contractId");
		if (originOrderId == null || !originOrderId.matches("[A-Za-z0-9][A-Za-z0-9_-]{0,63}")) {
			throw McpToolException.invalidArgument("originOrderId 必填，仅支持 1-64 位字母、数字、下划线和连字符");
		}
		if (action == null) {
			throw McpToolException.invalidArgument("action 不能为空，可选 BK、SK、BP、SP");
		}
		McpValidation.positiveFinite(volume, "volume", false);
		McpValidation.positiveFinite(price, "price", true);
		McpValidation.positiveFinite(takeProfit, "takeProfit", true);
		McpValidation.positiveFinite(stopLoss, "stopLoss", true);
		if (contract == null || !contract.tradable()) {
			throw McpToolException.invalidArgument("合约不存在或不可交易");
		}
		double minimum = price == 0 ? contract.minMarketOrderVolume() : contract.minLimitOrderVolume();
		double maximum = price == 0 ? contract.maxMarketOrderVolume() : contract.maxLimitOrderVolume();
		if ((minimum > 0 && volume < minimum) || (maximum > 0 && volume > maximum)) {
			throw McpToolException.invalidArgument("volume 超出合约允许范围 [" + minimum + ", " + maximum + "]");
		}
		if (BigDecimal.valueOf(volume).stripTrailingZeros().scale() > contract.quantityPrecision()) {
			throw McpToolException.invalidArgument("volume 小数精度超过合约限制");
		}
		if (price > 0 && contract.priceTick() > 0) {
			double ticks = price / contract.priceTick();
			if (Math.abs(ticks - Math.rint(ticks)) > 0.000001) {
				throw McpToolException.invalidArgument("price 必须符合最小变动价位 " + contract.priceTick());
			}
		}
	}

	public SubmitOrderReq toSubmitOrderReq(Contract contract) {
		return SubmitOrderReq.builder()
				.gatewayId(gatewayId)
				.originOrderId(originOrderId)
				.contract(contract)
				.volume(volume)
				.price(price)
				.direction(action.getDirection())
				.offsetFlag(action.getOffsetFlag())
				.takeProfit(takeProfit)
				.stopLoss(stopLoss)
				.build();
	}
}
