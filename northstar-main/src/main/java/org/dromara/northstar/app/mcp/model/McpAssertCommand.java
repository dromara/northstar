package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.review.AssertRequest;
import org.dromara.northstar.common.model.review.IndicatorSpec;

public record McpAssertCommand(String accountId, String strategyId, String contractId, Interval interval,
		List<IndicatorSpec> indicators, Integer barCount, String provider, String model) {

	public AssertRequest toRequest() {
		McpValidation.requireText(accountId, "accountId");
		McpValidation.requireText(contractId, "contractId");
		if (interval == null) {
			throw McpToolException.invalidArgument("interval 不能为空");
		}
		McpValidation.requireText(provider, "provider");
		if (barCount != null && (barCount < 1 || barCount > 600)) {
			throw McpToolException.invalidArgument("barCount 必须在 1 到 600 之间");
		}
		if (indicators != null) {
			if (indicators.size() > 20) {
				throw McpToolException.invalidArgument("指标数量不能超过 20 个");
			}
			indicators.forEach(spec -> {
				if (spec == null) {
					throw McpToolException.invalidArgument("指标规格不能为空");
				}
				McpValidation.requireText(spec.type(), "indicators.type");
			});
		}
		return new AssertRequest(accountId, strategyId, contractId, interval, indicators, barCount, provider, model);
	}
}
