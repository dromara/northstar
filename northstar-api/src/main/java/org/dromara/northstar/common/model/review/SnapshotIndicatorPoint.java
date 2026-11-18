package org.dromara.northstar.common.model.review;

import java.util.Map;

/**
 * 指标序列中的单个时点数值
 * @param time		bar 时间戳
 * @param values	指标线名到数值的映射（如 {ma: ..} 或 {dif, dea, hist}）
 */
public record SnapshotIndicatorPoint(
		long time,
		Map<String, Double> values) {

}
