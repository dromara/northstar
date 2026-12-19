package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.common.constant.ModuleUsage;
import org.dromara.northstar.common.model.ContractSimpleInfo;

public record McpModuleEnablePreview(String moduleName, ModuleUsage usage, List<String> bindedAccounts,
		List<ContractSimpleInfo> bindedContracts, String requiredScope, String confirmationToken) {
}
