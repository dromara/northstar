package org.dromara.northstar.common.model.review;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;

/**
 * 入场断言请求。
 * 图表数据由服务端按合约与指标规格生成（取最近 barCount 根K线并重算指标），
 * 与复盘图表共用同一口径，前端不再上传快照数值。
 */
public record AssertRequest(
		String accountId,
		/** 引用的AI策略ID（可空） */
		String strategyId,
		/** 断言目标合约 */
		String contractId,
		/** K线周期 */
		Interval interval,
		/** 指标规格清单（来自图表当前指标或偏好预设，可空） */
		List<IndicatorSpec> indicators,
		/** 取最近K线根数（可空，缺省300，上限600） */
		Integer barCount,
		/** 大模型平台（LlmProvider 名） */
		String provider,
		/** 模型名（可空，缺省用平台默认） */
		String model) {

}
