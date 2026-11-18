package org.dromara.northstar.common.model.review;

import java.util.List;

/**
 * 批注保存/更新请求（幂等：同关联键重复提交为更新）
 */
public record ReviewNoteDTO(
		String accountId,
		String openTradeId,
		String closeTradeId,
		/** 开仓成交时间戳（可空，用于成交号跨交易日重复时消歧） */
		Long openTimestamp,
		/** 平仓成交时间戳（可空，同上） */
		Long closeTimestamp,
		Verdict verdict,
		String openReason,
		String closeReason,
		List<String> tags,
		List<ReviewPerspective> perspectives) {

}
