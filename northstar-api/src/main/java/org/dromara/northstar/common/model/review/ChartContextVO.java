package org.dromara.northstar.common.model.review;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;

/**
 * 图表上下文：指定回合在某周期下的K线序列与指标序列，供前端图表与大模型共用口径
 */
public record ChartContextVO(
		String contractId,
		Interval interval,
		long openTimestamp,
		long closeTimestamp,
		/** K线序列（升序），标注了持仓窗口前后各N/M根上下文 */
		List<SnapshotBar> bars,
		/** 开仓点对应的 bars 下标（-1 表示不在序列内） */
		int openIndex,
		/** 平仓点对应的 bars 下标（-1 表示不在序列内） */
		int closeIndex,
		/** 指标序列（按传入的指标规格重算） */
		List<SnapshotIndicator> indicators,
		/** 历史数据是否可用 */
		boolean dataAvailable,
		/** 开/平仓锚点是否命中K线序列（false 时 openIndex/closeIndex 不可用于标注） */
		boolean anchorsMatched) {

}
