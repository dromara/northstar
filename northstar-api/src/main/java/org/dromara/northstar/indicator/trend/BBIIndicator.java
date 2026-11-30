package org.dromara.northstar.indicator.trend;

import java.util.ArrayList;
import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;

/**
 * BBI多空指标
 * 公式：BBI = (MA(CLOSE,P1) + MA(CLOSE,P2) + MA(CLOSE,P3) + MA(CLOSE,P4)) / 4
 * 在最长的均线周期攒满前不输出，与主流图表软件口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "BBI", defaultParams = {3, 6, 12, 24})
public class BBIIndicator extends AbstractIndicator implements Indicator {

	private List<Indicator> mas = new ArrayList<>();
	private Indicator closeWindow;	// 仅用于判断最长周期是否攒满

	public BBIIndicator(Contract c, Interval interval) {
		this(Configuration.builder().indicatorName("BBI").contract(c).interval(interval).build(),
				3, 6, 12, 24);
	}

	public BBIIndicator(Configuration cfg, int... periods) {
		super(cfg);
		int maxPeriod = 0;
		for(int p : periods) {
			maxPeriod = Math.max(maxPeriod, p);
			mas.add(new MAIndicator(cfg.toBuilder().indicatorName(cfg.indicatorName() + "_ma" + p).visible(false).build(), p));
		}
		closeWindow = new SimpleValueIndicator(cfg.toBuilder().cacheLength(maxPeriod).valueType(ValueType.CLOSE).visible(false).build());
	}

	@Override
	public List<Indicator> dependencies() {
		List<Indicator> deps = new ArrayList<>(mas);
		deps.add(closeWindow);
		return deps;
	}

	@Override
	protected Num evaluate(Num num) {
		if(!closeWindow.isReady()) {
			return Num.NaN();
		}
		double sum = mas.stream().mapToDouble(ma -> ma.value(0)).sum();
		return Num.of(sum / mas.size(), num.timestamp(), num.unstable());
	}

}
