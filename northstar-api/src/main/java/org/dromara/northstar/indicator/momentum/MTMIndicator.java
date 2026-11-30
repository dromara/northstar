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
import org.dromara.northstar.indicator.trend.MAIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * MTM动量指标
 * 公式：MTM = CLOSE - REF(CLOSE,N)；MAMTM = MA(MTM,M)
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "MTM", defaultParams = {12, 6})
public class MTMIndicator extends AbstractMultiIndicator implements MultiIndicator {

	public static final String MTM = "MTM";
	public static final String MAMTM = "MAMTM";

	private Indicator mtm;
	private Indicator maMtm;

	public MTMIndicator(Contract c, Interval interval, int barCount, int maBarCount) {
		this(Configuration.builder().indicatorName("MTM").contract(c).interval(interval).build(), barCount, maBarCount);
	}

	public MTMIndicator(Configuration base, int barCount, int maBarCount) {
		super(base);
		mtm = new MtmLine(base.toBuilder().indicatorName(MTM).build(), barCount).withPlacement(IndicatorPlacement.SUB);
		maMtm = new MAIndicator(base.toBuilder().indicatorName(MAMTM).build(), mtm, maBarCount, true).withPlacement(IndicatorPlacement.SUB);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(maMtm);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(mtm, maMtm);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case MTM -> mtm;
			case MAMTM -> maMtm;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return MTM;
	}

	/**
	 * MTM线：当前收盘价与N个周期前收盘价之差，窗口攒满前不输出
	 */
	private static class MtmLine extends AbstractIndicator implements Indicator {

		private Indicator close;
		private int barCount;

		public MtmLine(Configuration cfg, int barCount) {
			super(cfg);
			this.barCount = barCount;
			close = new SimpleValueIndicator(
					cfg.toBuilder().cacheLength(barCount + 1).valueType(ValueType.CLOSE).visible(false).build());
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(close);
		}

		@Override
		protected Num evaluate(Num num) {
			if(!close.isReady()) {
				return Num.NaN();
			}
			return Num.of(close.value(0) - close.value(-barCount), num.timestamp(), num.unstable());
		}
	}

}
