package org.dromara.northstar.common.model.review;

/**
 * 快照K线
 */
public record SnapshotBar(
		long time,
		double open,
		double high,
		double low,
		double close,
		double volume,
		double turnover) {

}
