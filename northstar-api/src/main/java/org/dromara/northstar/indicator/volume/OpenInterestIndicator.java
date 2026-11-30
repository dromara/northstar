package org.dromara.northstar.indicator.volume;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;

/**
 * OI持仓量指标：直接透传K线持仓量
 */
@ChartIndicatorType(type = "OI")
public class OpenInterestIndicator extends AbstractIndicator {

	public OpenInterestIndicator(Contract c, Interval interval) {
		super(Configuration.builder().indicatorName("OI").contract(c).interval(interval)
				.valueType(ValueType.OI).build());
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
