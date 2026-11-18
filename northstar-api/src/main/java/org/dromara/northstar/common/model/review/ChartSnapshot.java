package org.dromara.northstar.common.model.review;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;

/**
 * 图表快照：仅用于入场断言输入（前端捕获，前端是"可见范围"的唯一真相源）
 */
public record ChartSnapshot(
		/** 捕获时间戳 */
		long capturedAt,
		String contractId,
		Interval interval,
		/** 可见范围起点（bar时间戳） */
		long visibleFrom,
		/** 可见范围终点 */
		long visibleTo,
		/** 可见范围内K线 */
		List<SnapshotBar> bars,
		/** 可见范围内各指标的数值序列 */
		List<SnapshotIndicator> indicators) {

}
