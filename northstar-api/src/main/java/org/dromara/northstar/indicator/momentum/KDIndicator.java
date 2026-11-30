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
import org.dromara.northstar.indicator.helper.HHVIndicator;
import org.dromara.northstar.indicator.helper.LLVIndicator;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.trend.SMAIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * KD指标
 * N,M1,M2为KD指标参数
 * RSV:=(CLOSE-LLV(LOW,N))/(HHV(HIGH,N)-LLV(LOW,N))*100;//收盘价与N周期最低值做差，N周期最高值与N周期最低值做差，两差之间做比值。
 * K:SMA(RSV,M1,1);//RSV的M1日移动平均值，1为权重
 * D:SMA(K,M2,1);//K的M2日移动平均值，1为权重
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "KDJ", defaultParams = {9, 3, 3})
public class KDIndicator extends AbstractMultiIndicator implements MultiIndicator{

	public static final String K = "K";
	public static final String D = "D";

	private Indicator k;
	private Indicator d;

	public KDIndicator(Contract c, Interval interval, int barCount, int m1, int m2) {
		this(Configuration.builder().indicatorName("KD").contract(c).interval(interval).build(),
				barCount, m1, m2);
	}

	public KDIndicator(Configuration base, int barCount, int m1, int m2) {
		super(base);
		Indicator rsv = new RSVIndicator(base.toBuilder().visible(false).build(), barCount);
		k = new SMAIndicator(base.toBuilder().indicatorName(K).build(), rsv, m1, 1).withPlacement(IndicatorPlacement.SUB);
		d = new SMAIndicator(base.toBuilder().indicatorName(D).build(), k, m2, 1).withPlacement(IndicatorPlacement.SUB);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(d);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(k, d);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case K -> k;
			case D -> d;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return "KD";
	}

	private static class RSVIndicator extends AbstractIndicator implements Indicator {

		private Indicator close;
		private Indicator high;
		private Indicator low;
		private Indicator llv;
		private Indicator hhv;

		protected RSVIndicator(Configuration cfg, int barCount) {
			super(cfg);
			close = new SimpleValueIndicator(cfg.toBuilder().valueType(ValueType.CLOSE).visible(false).build());
			high = new SimpleValueIndicator(cfg.toBuilder().cacheLength(barCount).valueType(ValueType.HIGH).visible(false).build());
			low = new SimpleValueIndicator(cfg.toBuilder().cacheLength(barCount).valueType(ValueType.LOW).visible(false).build());
			llv = new LLVIndicator(cfg.toBuilder().visible(false).build(), low);
			hhv = new HHVIndicator(cfg.toBuilder().visible(false).build(), high);
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(close, llv, hhv);
		}

		@Override
		protected Num evaluate(Num num) {
			double val = (close.value(0) - llv.value(0)) / (hhv.value(0) - llv.value(0)) * 100;
			return Num.of(val, num.timestamp(), num.unstable()) ;
		}

	}
}
