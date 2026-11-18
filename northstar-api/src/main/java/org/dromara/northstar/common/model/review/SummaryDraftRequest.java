package org.dromara.northstar.common.model.review;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;

/**
 * LLM 总结起草请求
 */
public record SummaryDraftRequest(
		/** K线周期（缺省时按批注视角或持仓时长推导） */
		Interval interval,
		/** 指标规格清单（来自图表偏好预设） */
		List<IndicatorSpec> indicators,
		/** 大模型平台（LlmProvider 名） */
		String provider,
		/** 模型名（可空，缺省用平台默认） */
		String model) {

}
