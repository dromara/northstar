package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.common.model.review.StrategyDistillRequest;

public record McpStrategyDistillCommand(String accountId, String provider, String model) {

	public StrategyDistillRequest toRequest() {
		McpValidation.requireText(accountId, "accountId");
		McpValidation.requireText(provider, "provider");
		return new StrategyDistillRequest(accountId, provider, model);
	}
}
