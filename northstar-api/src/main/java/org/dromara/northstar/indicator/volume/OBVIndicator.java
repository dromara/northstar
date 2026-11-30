package org.dromara.northstar.indicator.volume;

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
 * OBV能量潮指标
 * 公式：收盘价高于前收则累加成交量，低于前收则累减成交量；MAOBV = MA(OBV,N)
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "OBV", defaultParams = {30})
public class OBVIndicator extends AbstractMultiIndicator implements MultiIndicator {

	public static final String OBV = "OBV";
	public static final String MAOBV = "MAOBV";

	private Indicator obv;
	private Indicator maObv;
	
	public OBVIndicator(Contract c, Interval interval, int maBarCount) {
		this(Configuration.builder().indicatorName("OBV").contract(c).interval(interval).build(), maBarCount);
	}

	public OBVIndicator(Configuration base, int maBarCount) {
		super(base);
		obv = new ObvLine(base.toBuilder().indicatorName(OBV).build()).withPlacement(IndicatorPlacement.SUB);
		maObv = new MAIndicator(base.toBuilder().indicatorName(MAOBV).build(), obv, maBarCount, true).withPlacement(IndicatorPlacement.SUB);
	}
	
	@Override
	public List<Indicator> dependencies() {
		return List.of(maObv);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(obv, maObv);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case OBV -> obv;
			case MAOBV -> maObv;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return OBV;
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
