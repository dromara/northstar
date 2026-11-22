package org.dromara.northstar.indicator.helper;

import org.apache.commons.math3.stat.descriptive.moment.StandardDeviation;

/**
 * 指标计算逻辑工具
 * 沉淀指标间的纯计算逻辑（加权求和、加权求差、标准差），供各指标实现类复用与委托
 * @author KevinHuangwl
 *
 */
public final class IndicatorMath {

	private IndicatorMath() {}

	/**
	 * 两值之和：value1 + value2
	 */
	public static double sum(double value1, double value2) {
		return value1 + value2;
	}

	/**
	 * 两值加权之和：value1 * multiplier1 + value2 * multiplier2
	 */
	public static double sum(double value1, double multiplier1, double value2, double multiplier2) {
		return value1 * multiplier1 + value2 * multiplier2;
	}

	/**
	 * 两值之差：value1 - value2
	 */
	public static double diff(double value1, double value2) {
		return value1 - value2;
	}

	/**
	 * 两值加权之差：value1 * multiplier1 - value2 * multiplier2
	 */
	public static double diff(double value1, double multiplier1, double value2, double multiplier2) {
		return value1 * multiplier1 - value2 * multiplier2;
	}

	/**
	 * 总体标准差（除以N而非N-1），与ta4j、KLineCharts及经典布林带口径一致
	 * @param data	样本数据
	 */
	public static double std(double[] data) {
		return new StandardDeviation(false).evaluate(data);	// 不做贝塞尔校正
	}

}
