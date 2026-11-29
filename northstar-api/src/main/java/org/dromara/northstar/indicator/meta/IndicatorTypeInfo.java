package org.dromara.northstar.indicator.meta;

import org.dromara.northstar.common.constant.IndicatorPlacement;

/**
 * 图表指标类型元数据：前端指标选项、参数编辑与多周期展开的统一事实来源。
 * 单值指标指一个指标对象只代表一条指标线（如 MA、EMA、SMA、RSI）；
 * 多值指标指一个指标对象包含多条指标线（如 MACD 含 DIFF/DEA/MACD，BOLL 含 MID/UPPER/LOWER）。
 */
public record IndicatorTypeInfo(
		/** 指标类型（如 MA/MACD/BOLL） */
		String type,
		/** 是否多值指标 */
		boolean multiValued,
		/** 参数个数（0 表示无参指标，参数编辑表单不出现输入框） */
		int paramCount,
		/** 默认参数（长度与 paramCount 一致） */
		int[] defaultParams,
		/** 主副图归属 */
		IndicatorPlacement placement) {

	/** 是否支持多周期展开：单参数的单值指标（如 MA(5,10,20) 展开为三条线） */
	public boolean multiPeriod() {
		return !multiValued && paramCount == 1;
	}
}
