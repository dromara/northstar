package org.dromara.northstar.indicator.trend;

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

import lombok.Getter;

/**
 * DMA平行线差指标
 * 公式：DMA = MA(CLOSE,P1) - MA(CLOSE,P2)；AMA = MA(DMA,P3)
 * 在最长的均线周期攒满前不输出，与主流图表软件口径一致
 * @author KevinHuangwl
 *
 */
@Getter
public class DMAIndicator extends AbstractIndicator implements Indicator {

	private Indicator dma;
	private Indicator ama;

	public DMAIndicator(Contract c, Interval interval, int shortPeriod, int longPeriod, int midPeriod) {
		this(Configuration.builder().indicatorName("DMA").contract(c).interval(interval).group("DMA")
				.placement(IndicatorPlacement.SUB).build(), shortPeriod, longPeriod, midPeriod);
	}

	public DMAIndicator(Configuration base, int shortPeriod, int longPeriod, int midPeriod) {
		super(base.toBuilder().visible(false).build());
		int maxPeriod = Math.max(shortPeriod, longPeriod);
		Indicator closeWindow = new SimpleValueIndicator(
				base.toBuilder().cacheLength(maxPeriod).valueType(ValueType.CLOSE).visible(false).build());
		Indicator maShort = new MAIndicator(base.toBuilder().indicatorName("DMA_ma" + shortPeriod).visible(false).build(), shortPeriod);
		Indicator maLong = new MAIndicator(base.toBuilder().indicatorName("DMA_ma" + longPeriod).visible(false).build(), longPeriod);
		dma = new GatedDiffIndicator(base.toBuilder().indicatorName("DMA").build(), maShort, maLong, closeWindow);
		ama = new MAIndicator(base.toBuilder().indicatorName("AMA").build(), dma, midPeriod, true);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(ama);
	}

	@Override
	protected Num evaluate(Num num) {
		return dma.get(0);
	}

	/**
	 * 带就绪门槛的差值指标：门槛指标未攒满窗口前不输出
	 */
	private static class GatedDiffIndicator extends AbstractIndicator implements Indicator {

		private Indicator line1;
		private Indicator line2;
		private Indicator gate;

		public GatedDiffIndicator(Configuration cfg, Indicator line1, Indicator line2, Indicator gate) {
			super(cfg);
			this.line1 = line1;
			this.line2 = line2;
			this.gate = gate;
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(gate, line1, line2);
		}

		@Override
		protected Num evaluate(Num num) {
			if(!gate.isReady()) {
				return Num.NaN();
			}
			return Num.of(line1.value(0) - line2.value(0), num.timestamp(), num.unstable());
		}
	}

}
