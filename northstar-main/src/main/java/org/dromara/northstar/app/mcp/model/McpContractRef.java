package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.model.ContractSimpleInfo;
import org.springframework.ai.mcp.annotation.McpToolParam;

public record McpContractRef(String id, String name, String symbol, String unifiedSymbol, ChannelType channelType,
		@McpToolParam(required = false) Integer precision,
		@McpToolParam(required = false) Integer quantityPrecision,
		@McpToolParam(required = false) String dueDate) {

	public ContractSimpleInfo toContractSimpleInfo() {
		return ContractSimpleInfo.builder()
				.id(id)
				.name(name)
				.symbol(symbol)
				.unifiedSymbol(unifiedSymbol)
				.channelType(channelType)
				.precision(precision == null ? 0 : precision)
				.quantityPrecision(quantityPrecision == null ? 0 : quantityPrecision)
				.dueDate(dueDate)
				.build();
	}
}
