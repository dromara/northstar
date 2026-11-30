package org.dromara.northstar.indicator.momentum;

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
import org.dromara.northstar.indicator.model.RingArray;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * CCI顺势指标
 * 公式：TP = (HIGH + LOW + CLOSE) / 3；MA = MA(TP,N)；MD = AVE(ABS(TP - MA),N)；
 * CCI = (TP - MA) / MD / 0.015
 * 在窗口攒满前不输出，与主流图表软件口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "CCI", defaultParams = {20})
public class CCIIndicator extends AbstractIndicator implements Indicator {
	@Override
	public IndicatorPlacement placement() {
		return IndicatorPlacement.SUB;
	}


	private Indicator high;
	private Indicator low;
	private Indicator close;
	private RingArray<Num> tpWindow;

	public CCIIndicator(Contract c, Interval interval, int barCount) {
		this(Configuration.builder().indicatorName("CCI" + barCount).contract(c).interval(interval)
				.build(), barCount);
	}

	public CCIIndicator(Configuration cfg, int barCount) {
		super(cfg);
		high = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.HIGH).visible(false).build());
		low = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.LOW).visible(false).build());
		close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.CLOSE).visible(false).build());
		tpWindow = new RingArray<>(barCount);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(high, low, close);
	}

	@Override
	protected Num evaluate(Num num) {
		double tp = (high.value(0) + low.value(0) + close.value(0)) / 3;
		tpWindow.update(Num.of(tp, num.timestamp(), num.unstable()), num.unstable());
		if(tpWindow.size() < tpWindow.length()) {
			return Num.NaN();
		}
		List<Num> tps = tpWindow.toList();
		double ma = tps.stream().mapToDouble(Num::value).average().orElse(0);
		double md = tps.stream().mapToDouble(t -> Math.abs(t.value() - ma)).average().orElse(0);
		double val = md == 0 ? 0 : (tp - ma) / md / 0.015;
		return Num.of(val, num.timestamp(), num.unstable());
	}

}
