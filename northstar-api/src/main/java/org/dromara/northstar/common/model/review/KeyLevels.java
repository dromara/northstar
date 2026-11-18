package org.dromara.northstar.common.model.review;

/**
 * 参考关键价位（均可空）
 */
public record KeyLevels(
		Double entryZoneLow,
		Double entryZoneHigh,
		Double stopLoss,
		Double takeProfit) {

}
