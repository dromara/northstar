package org.dromara.northstar.common.model.review;

import org.dromara.northstar.common.constant.Interval;

/**
 * 图表上下文：指定回合在某周期下的图表数据（K线 + 指标序列，{@link ChartVO} 承载），
 * 供前端图表渲染与大模型摘要共用同一份数据，保证「所见即所得」
 */
public record ChartContextVO(
		String contractId,
		Interval interval,
		long openTimestamp,
		long closeTimestamp,
		/** 图表数据（K线序列升序 + 服务端重算的指标序列） */
		ChartVO chart,
		/** 开仓点对应的 bars 下标（-1 表示不在序列内） */
		int openIndex,
		/** 平仓点对应的 bars 下标（-1 表示不在序列内） */
		int closeIndex,
		/** 历史数据是否可用 */
		boolean dataAvailable,
		/** 开/平仓锚点是否命中K线序列（false 时 openIndex/closeIndex 不可用于标注） */
		boolean anchorsMatched) {

}
