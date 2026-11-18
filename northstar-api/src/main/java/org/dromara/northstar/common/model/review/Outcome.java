package org.dromara.northstar.common.model.review;

/**
 * 交易结果（由盈亏动态判定，不落库，避免与 dealRecord 口径漂移）
 */
public enum Outcome {

	WIN,

	LOSS,

	BREAKEVEN;
}
