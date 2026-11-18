package org.dromara.northstar.common.model.review;

/**
 * 入场断言请求
 */
public record AssertRequest(
		String accountId,
		/** 引用的智能策略ID（可空） */
		String strategyId,
		/** 当下图表快照（前端捕获） */
		ChartSnapshot snapshot,
		/** 大模型平台（LlmProvider 名） */
		String provider,
		/** 模型名（可空，缺省用平台默认） */
		String model) {

}
