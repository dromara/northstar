package org.dromara.northstar.indicator.trend;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * BIAS乖离率指标
 * 公式：BIAS = (CLOSE - MA(CLOSE,N)) / MA(CLOSE,N) * 100
 * 在均线周期攒满前不输出，与主流图表软件口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "BIAS", defaultParams = {6})
public class BIASIndicator extends AbstractIndicator implements Indicator {
	@Override
	public IndicatorPlacement placement() {
		return IndicatorPlacement.SUB;
	}


	private Indicator close;
	private Indicator ma;

	public BIASIndicator(Contract c, Interval interval, int barCount) {
		this(Configuration.builder().indicatorName("BIAS" + barCount).contract(c).interval(interval)
				.build(), barCount);
	}

	public BIASIndicator(Configuration cfg, int barCount) {
		super(cfg);
		close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(barCount).valueType(ValueType.CLOSE).visible(false).build());
		ma = new MAIndicator(cfg.toBuilder().indicatorName(cfg.indicatorName() + "_ma").visible(false).build(), barCount);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(close, ma);
	}

	@Override
	protected Num evaluate(Num num) {
		if(!close.isReady()) {
			return Num.NaN();
		}
		double maVal = ma.value(0);
		if(maVal == 0) {
			return Num.of(0, num.timestamp(), num.unstable());
		}
		return Num.of((close.value(0) - maVal) / maVal * 100, num.timestamp(), num.unstable());
	}

}
