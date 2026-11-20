package org.dromara.northstar.common.model.review;

/**
 * 断言结果：一次手动触发断言的输出载体（SSE done 事件载荷）。
 * 仅供一次性参考，不落库、不参与后续评价体系。
 */
public record AssertionRecord(
		String id,
		String accountId,
		String contractId,
		/** 当下图表数据（服务端生成的K线与指标序列） */
		ChartVO chart,
		/** 当下账户状态 */
		AccountState accountState,
		/** 引用的智能策略ID（null=未引用策略） */
		String strategyId,
		AssertVerdict verdict,
		/** 置信度 0-100 */
		int confidence,
		/** 理由 */
		String reasoning,
		/** 参考关键价位（可空） */
		KeyLevels keyLevels,
		String provider,
		long createdAt) {

}
