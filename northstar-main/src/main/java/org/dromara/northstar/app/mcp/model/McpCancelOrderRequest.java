package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.common.model.core.CancelOrderReq;
import org.springframework.ai.mcp.annotation.McpToolParam;

public record McpCancelOrderRequest(String gatewayId, String originOrderId,
		@McpToolParam(required = false) String orderId) {

	public CancelOrderReq toCancelOrderReq() {
		return CancelOrderReq.builder().gatewayId(gatewayId).originOrderId(originOrderId).orderId(orderId).build();
	}
}
