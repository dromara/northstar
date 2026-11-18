package org.dromara.northstar.common.model.review;

import java.util.List;
import java.util.Map;

/**
 * 指标规格（图表偏好预设传入的指标参数清单，服务端据此重算指标序列）
 */
public record IndicatorSpec(
		/** 指标类型：MA/EMA/MACD/BOLL/RSI/SMA/KD/ATR/PBX */
		String type,
		/** 参数（如 period/short/long/signal/multiplier/weight/m1/m2 或 p1..p6） */
		Map<String, Object> params) {

}
