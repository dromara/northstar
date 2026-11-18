package org.dromara.northstar.common.model.review;

import java.util.List;

import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

/**
 * 复盘记录合并视图：dealRecord（只读事实）左连接 ReviewNote（批注）
 */
public record ReviewRecordVO(
		// ---- dealRecord 事实字段 ----
		String accountId,
		String openTradeId,
		String closeTradeId,
		String name,
		String symbol,
		String contractId,
		PositionDirectionEnum direction,
		double volume,
		double openPrice,
		double closePrice,
		long openTimestamp,
		long closeTimestamp,
		double profit,
		double transactionFee,
		/** 由盈亏动态判定 */
		Outcome outcome,
		// ---- 批注字段（无批注时为 null/空） ----
		String noteId,
		ReviewState reviewState,
		Verdict verdict,
		List<String> tags,
		SummaryStatus summaryStatus,
		long noteUpdatedAt) {

}
