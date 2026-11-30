package org.dromara.northstar.indicator.trend;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;

/**
 * SAR抛物线转向指标
 * 算法与KLineCharts内置SAR一致：
 * 上涨时，SAR = 前SAR + AF * (EP - 前SAR)，EP为趋势内最高价，AF为加速因子（每创新高累加步长，不超过上限），
 * SAR不得高于近两根K线最低价；当SAR被最低价击穿时趋势反转为下跌，反之亦然
 *
 * 注意：该指标内部维护趋势状态，同一根K线的重复更新（不稳定值）会重复驱动状态机，
 * 因此只适用于每根K线只更新一次的场景（如复盘批量重算）
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "SAR", defaultParams = {2, 2, 20})
public class SARIndicator extends AbstractIndicator implements Indicator {

	private static final double EP_UNSET = -100;

	private Indicator high;
	private Indicator low;

	private double startAf;
	private double step;
	private double maxAf;

	private double af;
	private double ep = EP_UNSET;
	private double sar;
	private boolean increasing;

	public SARIndicator(Contract c, Interval interval) {
		this(Configuration.builder().indicatorName("SAR").contract(c).interval(interval)
				.lineStyle(LineStyle.DOTS).build(), 0.02, 0.02, 0.2);
	}

	public SARIndicator(Contract c, Interval interval, double startAf, double step, double maxAf) {
		this(Configuration.builder().indicatorName("SAR").contract(c).interval(interval)
				.lineStyle(LineStyle.DOTS).build(), startAf, step, maxAf);
	}

	public SARIndicator(Configuration cfg, double startAf, double step, double maxAf) {
		super(cfg);
		this.startAf = startAf;
		this.step = step;
		this.maxAf = maxAf;
		this.af = startAf;
		high = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.HIGH).visible(false).build());
		low = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.LOW).visible(false).build());
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(high, low);
	}

	@Override
	protected Num evaluate(Num num) {
		double h = high.value(0);
		double l = low.value(0);
		double prevH = high.get(-1).isNaN() ? h : high.value(-1);
		double prevL = low.get(-1).isNaN() ? l : low.value(-1);
		double preSar = sar;
		if(increasing) {
			if(ep == EP_UNSET || ep < h) {
				ep = h;
				af = Math.min(af + step, maxAf);
			}
			sar = preSar + af * (ep - preSar);
			double lowMin = Math.min(prevL, l);
			if(sar > l) {
				sar = ep;
				af = startAf;
				ep = EP_UNSET;
				increasing = false;
			} else if(sar > lowMin) {
				sar = lowMin;
			}
		} else {
			if(ep == EP_UNSET || ep > l) {
				ep = l;
				af = Math.min(af + step, maxAf);
			}
			sar = preSar + af * (ep - preSar);
			double highMax = Math.max(prevH, h);
			if(sar < h) {
				sar = ep;
				af = 0;
				ep = EP_UNSET;
				increasing = true;
			} else if(sar < highMax) {
				sar = highMax;
			}
		}
		return Num.of(sar, num.timestamp(), num.unstable());
	}

}
