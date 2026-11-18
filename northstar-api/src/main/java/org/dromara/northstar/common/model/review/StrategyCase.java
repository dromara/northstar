package org.dromara.northstar.common.model.review;

import java.util.List;

import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

/**
 * 智能策略案例：生成策略时冻结的原始交易记录快照。
 * 快照不外联 dealRecord/账户，账户或交易记录被移除后案例仍可完整查询。
 */
public record StrategyCase(
		String accountId,
		String contractId,
		String symbol,
		PositionDirectionEnum direction,
		double volume,
		double openPrice,
		double closePrice,
		long openTimestamp,
		long closeTimestamp,
		double profit,
		double transactionFee,
		/** 交易结果（由盈亏自动判定） */
		Outcome outcome,
		/** 正/反例判定（人工判定，与盈亏脱钩） */
		Verdict verdict,
		/** 多周期视角观察 */
		List<ReviewPerspective> perspectives,
		String openReason,
		String closeReason,
		List<String> tags) {

}
