package org.dromara.northstar.indicator.volume;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;

/**
 * VOL成交量指标：直接透传K线成交量
 */
@ChartIndicatorType(type = "VOL")
public class VolumeIndicator extends AbstractIndicator {

	public VolumeIndicator(Contract c, Interval interval) {
		super(Configuration.builder().indicatorName("VOL").contract(c).interval(interval)
				.valueType(ValueType.VOL_DELTA).lineStyle(LineStyle.BARS).build());
	}

	@Override
	public IndicatorPlacement placement() {
		return IndicatorPlacement.SUB;
	}

	@Override
	protected Num evaluate(Num num) {
		return num;
	}

}
