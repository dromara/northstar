package org.dromara.northstar.indicator.momentum;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.AbstractMultiIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.model.RingArray;
import org.dromara.northstar.indicator.trend.MAIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * PSY心理线指标
 * 公式：PSY = N日内上涨天数 / N * 100；MAPSY = MA(PSY,M)
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "PSY", defaultParams = {12, 6})
public class PSYIndicator extends AbstractMultiIndicator implements MultiIndicator {

	public static final String PSY = "PSY";
	public static final String MAPSY = "MAPSY";

	private Indicator psy;
	private Indicator maPsy;

	public PSYIndicator(Contract c, Interval interval, int barCount, int maBarCount) {
		this(Configuration.builder().indicatorName("PSY").contract(c).interval(interval).build(), barCount, maBarCount);
	}

	public PSYIndicator(Configuration base, int barCount, int maBarCount) {
		super(base);
		psy = new PsyLine(base.toBuilder().indicatorName(PSY).build(), barCount).withPlacement(IndicatorPlacement.SUB);
		maPsy = new MAIndicator(base.toBuilder().indicatorName(MAPSY).build(), psy, maBarCount, true).withPlacement(IndicatorPlacement.SUB);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(maPsy);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(psy, maPsy);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case PSY -> psy;
			case MAPSY -> maPsy;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return PSY;
	}

	/**
	 * PSY线：统计窗口内收盘价上涨（高于前收）的占比，窗口攒满前不输出
	 */
	private static class PsyLine extends AbstractIndicator implements Indicator {

		private Indicator close;
		private RingArray<Num> upFlags;

		public PsyLine(Configuration cfg, int barCount) {
			super(cfg);
			close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.CLOSE).visible(false).build());
			upFlags = new RingArray<>(barCount);
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(close);
		}

		@Override
		protected Num evaluate(Num num) {
			Num prevClose = close.get(-1);
			double upFlag = !prevClose.isNaN() && close.value(0) > prevClose.value() ? 1 : 0;
			upFlags.update(Num.of(upFlag, num.timestamp(), num.unstable()), num.unstable());
			if(upFlags.size() < upFlags.length()) {
				return Num.NaN();
			}
			double upCount = upFlags.toList().stream().mapToDouble(Num::value).sum();
			return Num.of(upCount / upFlags.length() * 100, num.timestamp(), num.unstable());
		}
	}

}
