package org.dromara.northstar.indicator.volatility;

import java.util.List;
import java.util.stream.Stream;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.AbstractMultiIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.helper.IndicatorMath;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.model.RingArray;
import org.dromara.northstar.indicator.trend.MAIndicator;

/**
 * 布林带指标
 * 中轨为N周期收盘价的简单均线，上下轨为中轨 ± 倍数 * N周期收盘价总体标准差
 *
 */
@ChartIndicatorType(type = "BOLL", defaultParams = {20, 2})
public class BOLLIndicator extends AbstractMultiIndicator implements MultiIndicator{

	public static final String MID = "MID";
	public static final String UPPER = "UPPER";
	public static final String LOWER = "LOWER";

	private Indicator mid;		// 中轨
	private Indicator upper;		// 上轨
	private Indicator lower;		// 下轨

	public BOLLIndicator(Contract c, Interval interval, int barCount, double multipler) {
		this(Configuration.builder().indicatorName("BOLL").contract(c).interval(interval).build(),
				barCount, multipler);
	}

	public BOLLIndicator(Configuration base, int barCount, double multipler) {
		super(base);
		mid = new MAIndicator(base.toBuilder().indicatorName(MID).build(), barCount);
		upper = new BandLine(base.toBuilder().indicatorName(UPPER).build(), barCount, multipler);
		lower = new BandLine(base.toBuilder().indicatorName(LOWER).build(), barCount, -multipler);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(upper, lower);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(mid, upper, lower);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case MID -> mid;
			case UPPER -> upper;
			case LOWER -> lower;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return "BOLL";
	}
	/**
	 * 上下轨线：中轨 ± 倍数 * 窗口标准差
	 * 标准差的样本窗口随线自持（直接消费K线收盘价），窗口攒满前不输出
	 */
	private class BandLine extends AbstractIndicator implements Indicator {

		private RingArray<Num> sample;
		private double multiplier;

		BandLine(Configuration cfg, int barCount, double multiplier) {
			super(cfg);
			this.sample = new RingArray<>(barCount);
			this.multiplier = multiplier;
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(mid);
		}

		@Override
		protected Num evaluate(Num num) {
			sample.update(num, num.unstable());
			if(sample.size() < sample.length()) {
				return Num.NaN();
			}
			double[] data = Stream.of(sample.toArray()).map(Num.class::cast).mapToDouble(Num::value).toArray();
			double std = IndicatorMath.std(data);
			return Num.of(IndicatorMath.sum(mid.value(0), 1, std, multiplier), num.timestamp(), num.unstable());
		}
	}
}
