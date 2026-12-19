package org.dromara.northstar.app.mcp.model;

import java.util.Map;

import org.dromara.northstar.common.model.LineTraderDTO;
import org.dromara.northstar.common.model.OverlayVO;
import org.springframework.ai.mcp.annotation.McpToolParam;

import com.alibaba.fastjson2.JSON;

public record McpLineTraderCommand(
		@McpToolParam(required = false) String positionDir,
		@McpToolParam(required = false) String id,
		@McpToolParam(required = false) Double orderPrice,
		@McpToolParam(required = false) Double stopLossPrice,
		@McpToolParam(required = false) Double takeProfitPrice,
		String accountGatewayId,
		String contractId,
		@McpToolParam(required = false) String contractName,
		@McpToolParam(required = false) Integer pricePrecision,
		@McpToolParam(required = false) Boolean anyPrice,
		int volume,
		@McpToolParam(required = false) Map<String, Object> overlay,
		@McpToolParam(required = false) LineTraderDTO.State state) {

	public LineTraderDTO toLineTraderDTO() {
		return LineTraderDTO.builder()
				.positionDir(positionDir)
				.id(id)
				.orderPrice(orderPrice)
				.stopLossPrice(stopLossPrice)
				.takeProfitPrice(takeProfitPrice)
				.accountGatewayId(accountGatewayId)
				.contractId(contractId)
				.contractName(contractName)
				.pricePrecision(pricePrecision == null ? 0 : pricePrecision)
				.isAnyPrice(Boolean.TRUE.equals(anyPrice))
				.volume(volume)
				.overlay(overlay == null ? null : JSON.parseObject(JSON.toJSONString(overlay), OverlayVO.class))
				.state(state == null ? LineTraderDTO.State.STANDBY : state)
				.build();
	}
}
