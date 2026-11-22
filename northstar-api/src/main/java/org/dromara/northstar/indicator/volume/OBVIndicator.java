package org.dromara.northstar.indicator.volume;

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
import org.dromara.northstar.indicator.trend.MAIndicator;

import lombok.Getter;

/**
 * OBV能量潮指标
 * 公式：收盘价高于前收则累加成交量，低于前收则累减成交量；MAOBV = MA(OBV,N)
 * @author KevinHuangwl
 *
 */
@Getter
public class OBVIndicator extends AbstractIndicator implements Indicator {

	private Indicator obv;
	private Indicator maObv;

	public OBVIndicator(Contract c, Interval interval, int maBarCount) {
		this(Configuration.builder().indicatorName("OBV").contract(c).interval(interval).group("OBV")
				.placement(IndicatorPlacement.SUB).build(), maBarCount);
	}

	public OBVIndicator(Configuration base, int maBarCount) {
		super(base.toBuilder().visible(false).build());
		obv = new ObvLine(base.toBuilder().indicatorName("OBV").build());
		maObv = new MAIndicator(base.toBuilder().indicatorName("MAOBV").build(), obv, maBarCount, true);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(maObv);
	}

	@Override
	protected Num evaluate(Num num) {
		return obv.get(0);
	}

	/**
	 * OBV线：按收盘涨跌方向累加/累减成交量
	 */
	private static class ObvLine extends AbstractIndicator implements Indicator {

		private Indicator close;
		private Indicator volume;

		public ObvLine(Configuration cfg) {
			super(cfg);
			close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.CLOSE).visible(false).build());
			volume = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.VOL_DELTA).visible(false).build());
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(close, volume);
		}

		@Override
		protected Num evaluate(Num num) {
			Num prevClose = close.get(-1);
			double delta = 0;
			if(!prevClose.isNaN()) {
				if(close.value(0) > prevClose.value()) {
					delta = volume.value(0);
				} else if(close.value(0) < prevClose.value()) {
					delta = -volume.value(0);
				}
			}
			Num head = ringBuf.get();
			double preObv = head == null ? 0 : head.unstable() ? get(-1).value() : head.value();
			return Num.of(preObv + delta, num.timestamp(), num.unstable());
		}
	}

}
