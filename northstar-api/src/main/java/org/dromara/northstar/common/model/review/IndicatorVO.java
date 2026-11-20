package org.dromara.northstar.common.model.review;

import java.util.List;

import org.dromara.northstar.common.model.IndicatorMetadata;
import org.dromara.northstar.common.model.TimeSeriesValue;

/**
 * 指标视图数据，用于前端生成K线指标图
 */
public record IndicatorVO (
		IndicatorMetadata metadata,
		List<TimeSeriesValue> data
		){

}
