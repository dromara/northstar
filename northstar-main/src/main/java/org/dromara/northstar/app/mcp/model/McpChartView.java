package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.common.model.review.IndicatorVO;
import org.springframework.ai.mcp.annotation.McpToolParam;

public record McpChartView(
		@McpToolParam(description = "K 线序列，时间为 epoch 毫秒，按时间升序") List<BarVO> bars,
		@McpToolParam(description = "指标线数组；每个元素是一条指标线，metadata.group/specType/name 的含义见工具描述，data 为该线的时间序列") List<IndicatorVO> indicators,
		@McpToolParam(description = "截断前的 K 线总条数") int total,
		@McpToolParam(description = "K 线及对应指标序列是否因 limit 被截断") boolean truncated) {

	public static McpChartView of(ChartVO chart, int limit) {
		List<BarVO> bars = chart.bars().stream().limit(limit).toList();
		int total = chart.bars().size();
		if (bars.size() == total) {
			return new McpChartView(bars, chart.indicators(), total, false);
		}
		if (bars.isEmpty()) {
			return new McpChartView(bars, List.of(), total, true);
		}
		long from = bars.getFirst().getTimestamp();
		long to = bars.getLast().getTimestamp();
		List<IndicatorVO> indicators = chart.indicators().stream()
				.map(indicator -> new IndicatorVO(indicator.metadata(), indicator.data().stream()
						.filter(value -> value.getTimestamp() >= from && value.getTimestamp() <= to)
						.toList()))
				.toList();
		return new McpChartView(bars, indicators, total, true);
	}
}
