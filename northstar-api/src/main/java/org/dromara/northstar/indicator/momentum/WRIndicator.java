package org.dromara.northstar.indicator.momentum;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.HHVIndicator;
import org.dromara.northstar.indicator.helper.LLVIndicator;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * WR威廉指标
 * 公式：WR = (CLOSE - HHV(HIGH,N)) / (HHV(HIGH,N) - LLV(LOW,N)) * 100
 * 取值范围[-100, 0]，与KLineCharts及ta4j口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "WR", defaultParams = {6})
public class WRIndicator extends AbstractIndicator implements Indicator {
	@Override
	public IndicatorPlacement placement() {
		return IndicatorPlacement.SUB;
	}


	private Indicator close;
	private Indicator hhv;
	private Indicator llv;

	public WRIndicator(Contract c, Interval interval, int barCount) {
		this(Configuration.builder().indicatorName("WR" + barCount).contract(c).interval(interval)
				.build(), barCount);
	}

	public WRIndicator(Configuration cfg, int barCount) {
		super(cfg);
		close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.CLOSE).visible(false).build());
		Indicator high = new SimpleValueIndicator(cfg.toBuilder().cacheLength(barCount).valueType(ValueType.HIGH).visible(false).build());
		Indicator low = new SimpleValueIndicator(cfg.toBuilder().cacheLength(barCount).valueType(ValueType.LOW).visible(false).build());
		hhv = new HHVIndicator(cfg.toBuilder().visible(false).build(), high);
		llv = new LLVIndicator(cfg.toBuilder().visible(false).build(), low);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(close, hhv, llv);
	}

	@Override
	protected Num evaluate(Num num) {
		if(hhv.get(0).isNaN() || llv.get(0).isNaN()) {
			return Num.NaN();
		}
		double range = hhv.value(0) - llv.value(0);
		double val = range == 0 ? 0 : (close.value(0) - hhv.value(0)) / range * 100;
		return Num.of(val, num.timestamp(), num.unstable());
	}

}
