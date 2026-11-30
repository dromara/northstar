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
 * ROC变动率指标
 * 公式：ROC = (CLOSE - REF(CLOSE,N)) / REF(CLOSE,N) * 100；MAROC = MA(ROC,M)
 * 与KLineCharts、ta4j口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "ROC", defaultParams = {12, 6})
public class ROCIndicator extends AbstractMultiIndicator implements MultiIndicator {

	public static final String ROC = "ROC";
	public static final String MAROC = "MAROC";

	private Indicator roc;
	private Indicator maRoc;

	public ROCIndicator(Contract c, Interval interval, int barCount, int maBarCount) {
		this(Configuration.builder().indicatorName("ROC").contract(c).interval(interval).build(), barCount, maBarCount);
	}

	public ROCIndicator(Configuration base, int barCount, int maBarCount) {
		super(base);
		roc = new RocLine(base.toBuilder().indicatorName(ROC).build(), barCount).withPlacement(IndicatorPlacement.SUB);
		maRoc = new MAIndicator(base.toBuilder().indicatorName(MAROC).build(), roc, maBarCount, true).withPlacement(IndicatorPlacement.SUB);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(maRoc);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(roc, maRoc);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case ROC -> roc;
			case MAROC -> maRoc;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return ROC;
	}

	/**
	 * ROC线：当历史不足N个周期时，退化为与最早可用收盘价比较（与KLineCharts、ta4j一致）
	 */
	private static class RocLine extends AbstractIndicator implements Indicator {

		private Indicator close;
		private int barCount;

		public RocLine(Configuration cfg, int barCount) {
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
			int available = close.getData().size();
			if(available < barCount) {
				return Num.NaN();
			}
			int lookback = Math.min(barCount, available - 1);
			double agoClose = close.value(-lookback);
			double val = agoClose == 0 ? 0 : (close.value(0) - agoClose) / agoClose * 100;
			return Num.of(val, num.timestamp(), num.unstable());
		}
	}

}
