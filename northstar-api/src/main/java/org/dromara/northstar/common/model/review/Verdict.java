package org.dromara.northstar.common.model.review;

/**
 * 复盘批注的正/反例判定（人工判定，与盈亏脱钩）
 * <p>
 * POSITIVE：值得重复的操作（含过程正确的亏损单）；NEGATIVE：似是而非、应避开的机会
 */
public enum Verdict {

	POSITIVE,

	NEGATIVE;
}
