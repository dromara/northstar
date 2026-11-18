package org.dromara.northstar.common.model.review;

/**
 * 复盘状态（由 dealRecord 与批注合并后动态推导）
 */
public enum ReviewState {

	/** 未复盘（无批注或批注无任何内容） */
	UNREVIEWED,

	/** 待判定（有内容但未做正/反例判定） */
	PENDING_VERDICT,

	/** 正例 */
	POSITIVE,

	/** 反例 */
	NEGATIVE;
}
