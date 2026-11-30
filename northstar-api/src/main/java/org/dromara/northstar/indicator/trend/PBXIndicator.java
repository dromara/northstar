package org.dromara.northstar.indicator.trend;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.AbstractMultiIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;

@ChartIndicatorType(type = "PBX", defaultParams = {4, 6, 9, 13, 18, 24})
public class PBXIndicator extends AbstractMultiIndicator implements MultiIndicator {

	public static final String PB1 = "PB1";
	public static final String PB2 = "PB2";
	public static final String PB3 = "PB3";
	public static final String PB4 = "PB4";
	public static final String PB5 = "PB5";
	public static final String PB6 = "PB6";

	private PuBuIndicator pb1;
	private PuBuIndicator pb2;
	private PuBuIndicator pb3;
	private PuBuIndicator pb4;
	private PuBuIndicator pb5;
	private PuBuIndicator pb6;

	public PBXIndicator(Contract c, Interval interval, int param1, int param2, int param3, int param4, int param5, int param6) {
		this(Configuration.builder().indicatorName("PBX").contract(c).interval(interval).build(),
				param1, param2, param3, param4, param5, param6);
	}

	public PBXIndicator(Configuration base, int param1, int param2, int param3, int param4, int param5, int param6) {
		super(base);
		pb1 = new PuBuIndicator(base.toBuilder().indicatorName(PB1).build(), param1);
		pb2 = new PuBuIndicator(base.toBuilder().indicatorName(PB2).build(), param2);
		pb3 = new PuBuIndicator(base.toBuilder().indicatorName(PB3).build(), param3);
		pb4 = new PuBuIndicator(base.toBuilder().indicatorName(PB4).build(), param4);
		pb5 = new PuBuIndicator(base.toBuilder().indicatorName(PB5).build(), param5);
		pb6 = new PuBuIndicator(base.toBuilder().indicatorName(PB6).build(), param6);
	}

	public PBXIndicator(Contract c, Interval interval) {
		this(c, interval, 4, 6, 9, 13, 18, 24);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(pb1, pb2, pb3, pb4, pb5, pb6);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(pb1, pb2, pb3, pb4, pb5, pb6);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case PB1 -> pb1;
			case PB2 -> pb2;
			case PB3 -> pb3;
			case PB4 -> pb4;
			case PB5 -> pb5;
			case PB6 -> pb6;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return "PBX";
	}

	private static class PuBuIndicator extends AbstractIndicator implements Indicator{

		private Indicator ema;
		private Indicator ma1;
		private Indicator ma2;

		public PuBuIndicator(Configuration cfg, int barCount) {
			super(cfg);
			// 就绪判断依赖各子指标缓存攒满，其缓存必须与各自计算窗口一致，不能跟随外部传入的大缓存
			ema = new EMAIndicator(cfg.toBuilder().indicatorName(cfg.indicatorName() + "_ema").cacheLength(barCount).visible(false).build(), barCount);
			ma1 = new MAIndicator(cfg.toBuilder().indicatorName(cfg.indicatorName() + "_ma1").cacheLength(barCount * 2).visible(false).build(), barCount * 2);
			ma2 = new MAIndicator(cfg.toBuilder().indicatorName(cfg.indicatorName() + "_ma2").cacheLength(barCount * 4).visible(false).build(), barCount * 4);
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(ema, ma1, ma2);
		}

		@Override
		protected Num evaluate(Num num) {
			if(!ema.isReady() || !ma1.isReady() || !ma2.isReady()) {
				return Num.NaN();
			}
			return Num.of((ema.value(0) + ma1.value(0) + ma2.value(0)) / 3, num.timestamp(), num.unstable());
		}

	}

}
