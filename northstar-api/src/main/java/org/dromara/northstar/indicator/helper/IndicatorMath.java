package org.dromara.northstar.indicator.helper;

import java.util.List;
import java.util.stream.Stream;

import org.apache.commons.math3.stat.descriptive.moment.StandardDeviation;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.model.RingArray;

/**
 * 指标组合运算工具
 * 提供指标之间的求和、求差、滑动窗口标准差等纯计算能力。
 * 这些运算本身不是业务指标，因此不作为公开的指标实现类存在，
 * 而是通过本工具的方法返回可挂入指标依赖树的运算节点
 * @author KevinHuangwl
 *
 */
public final class IndicatorMath {

	private IndicatorMath() {}

	/**
	 * 两指标值之差：line1 - line2
	 */
	public static Indicator diff(Configuration cfg, Indicator line1, Indicator line2) {
		return new CombineIndicator(cfg, line1, 1, line2, -1);
	}

	/**
	 * 两指标加权之差：line1 * multiplier1 - line2 * multiplier2
	 */
	public static Indicator diff(Configuration cfg, Indicator line1, double multiplier1, Indicator line2, double multiplier2) {
		return new CombineIndicator(cfg, line1, multiplier1, line2, -multiplier2);
	}

	/**
	 * 两指标值之和：line1 + line2
	 */
	public static Indicator sum(Configuration cfg, Indicator line1, Indicator line2) {
		return new CombineIndicator(cfg, line1, 1, line2, 1);
	}

	/**
	 * 两指标加权之和：line1 * multiplier1 + line2 * multiplier2
	 */
	public static Indicator sum(Configuration cfg, Indicator line1, double multiplier1, Indicator line2, double multiplier2) {
		return new CombineIndicator(cfg, line1, multiplier1, line2, multiplier2);
	}

	/**
	 * 滑动窗口标准差
	 * 采用总体标准差（除以N），与ta4j、KLineCharts及经典布林带口径一致；窗口攒满前不输出
	 * @param cfg
	 * @param barCount	样本窗口大小
	 */
	public static Indicator std(Configuration cfg, int barCount) {
		return new WindowedStdIndicator(cfg, barCount);
	}

	/**
	 * 两指标线性组合运算节点
	 */
	private static class CombineIndicator extends AbstractIndicator implements Indicator {

		private Indicator line1;
		private double multiplier1;
		private Indicator line2;
		private double multiplier2;

		CombineIndicator(Configuration cfg, Indicator line1, double multiplier1, Indicator line2, double multiplier2) {
			super(cfg);
			this.line1 = line1;
			this.multiplier1 = multiplier1;
			this.line2 = line2;
			this.multiplier2 = multiplier2;
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(line1, line2);
		}

		@Override
		protected Num evaluate(Num num) {
			return Num.of(line1.value(0) * multiplier1 + line2.value(0) * multiplier2, num.timestamp(), num.unstable());
		}
	}

	/**
	 * 滑动窗口标准差运算节点
	 */
	private static class WindowedStdIndicator extends AbstractIndicator implements Indicator {

		private RingArray<Num> sample;

		WindowedStdIndicator(Configuration cfg, int barCount) {
			super(cfg);
			sample = new RingArray<>(barCount);
		}

		@Override
		protected Num evaluate(Num num) {
			sample.update(num, num.unstable());
			if(sample.size() < sample.length()) {
				return Num.NaN();
			}
			double[] data = Stream.of(sample.toArray()).map(Num.class::cast).mapToDouble(Num::value).toArray();
			return Num.of(new StandardDeviation(false).evaluate(data), num.timestamp(), num.unstable());	// 不做贝塞尔校正（除以N而非N-1）
		}
	}

}
