package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.SummaryDraftRequest;

public record McpSummaryDraftCommand(Interval interval, List<IndicatorSpec> indicators, String provider, String model) {

	public SummaryDraftRequest toRequest() {
		McpValidation.requireText(provider, "provider");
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
		return new SummaryDraftRequest(interval, indicators, provider, model);
	}
}
