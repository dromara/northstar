package org.dromara.northstar.common.model.review;

import java.util.List;

import org.dromara.northstar.common.model.BarVO;

/**
 * K线图表数据对象
 */
public record ChartVO(
		List<BarVO> bars,
		List<IndicatorVO> indicators
		) {

}
