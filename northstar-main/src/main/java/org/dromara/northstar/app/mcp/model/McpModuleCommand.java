package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.common.constant.ClosingPolicy;
import org.dromara.northstar.common.constant.ModuleType;
import org.dromara.northstar.common.constant.ModuleUsage;
import org.dromara.northstar.common.model.ModuleDescription;
import org.springframework.ai.mcp.annotation.McpToolParam;

public record McpModuleCommand(String name, ModuleType type, ModuleUsage usage,
		@McpToolParam(required = false) Integer weeksOfDataForPreparation,
		@McpToolParam(required = false) Integer moduleCacheDataSize,
		@McpToolParam(required = false) ClosingPolicy closingPolicy,
		double initBalance,
		@McpToolParam(required = false) Double defaultVolume,
		@McpToolParam(required = false) Integer orderPlusTick,
		List<String> bindedAccounts,
		List<McpContractRef> bindedContracts,
		McpStrategyCommand strategySetting) {

	public ModuleDescription toModuleDescription() {
		return ModuleDescription.builder()
				.name(name)
				.type(type)
				.usage(usage)
				.weeksOfDataForPreparation(weeksOfDataForPreparation == null ? 0 : weeksOfDataForPreparation)
				.moduleCacheDataSize(moduleCacheDataSize == null ? 500 : moduleCacheDataSize)
				.closingPolicy(closingPolicy == null ? ClosingPolicy.FIRST_IN_FIRST_OUT : closingPolicy)
				.initBalance(initBalance)
				.defaultVolume(defaultVolume == null ? 1 : defaultVolume)
				.orderPlusTick(orderPlusTick == null ? 0 : orderPlusTick)
				.bindedAccounts(bindedAccounts)
				.bindedContracts(bindedContracts == null ? List.of()
						: bindedContracts.stream().map(McpContractRef::toContractSimpleInfo).toList())
				.strategySetting(strategySetting == null ? null : strategySetting.toStrategyMetaInfo())
				.build();
	}
}
