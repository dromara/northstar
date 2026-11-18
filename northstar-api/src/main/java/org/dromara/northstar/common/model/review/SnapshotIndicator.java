package org.dromara.northstar.common.model.review;

import java.util.List;
import java.util.Map;

/**
 * 快照指标：某指标在可见范围内的数值序列
 */
public record SnapshotIndicator(
		/** 显示名（如 MA20、MACD(12,26,9)） */
		String name,
		/** 指标类型：MA/EMA/MACD/BOLL/RSI... */
		String type,
		/** 参数 */
		Map<String, Object> params,
		/** 数值序列 */
		List<SnapshotIndicatorPoint> series) {

}
