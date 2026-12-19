package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.common.model.review.SmartStrategyUpdateDTO;

public record McpSmartStrategyUpdateCommand(String name, String prompt, Boolean enabled) {

	public SmartStrategyUpdateDTO toRequest() {
		if (name == null && prompt == null && enabled == null) {
			throw McpToolException.invalidArgument("name、prompt、enabled 至少提供一个");
		}
		if (name != null && name.length() > 200 || prompt != null && prompt.length() > 20_000) {
			throw McpToolException.invalidArgument("策略名称或提示词超过长度限制");
		}
		return new SmartStrategyUpdateDTO(name, prompt, enabled);
	}
}
