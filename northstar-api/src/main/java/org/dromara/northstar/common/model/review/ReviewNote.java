package org.dromara.northstar.common.model.review;

import java.util.List;

import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

/**
 * 复盘批注：挂接在一条账户层 dealRecord 上（一对零或一），
 * 记录人的输入（正/反例判定、开/平仓理由、标签、多周期视角）与大模型产物（总结）。
 * <p>
 * dealRecord 是只读事实数据，批注只叠加、不回写；以
 * {@code (accountId, openTradeId, closeTradeId)} 为业务唯一键。
 */
public record ReviewNote(
		/** UUID */
		String id,
		/** 账户网关ID */
		String accountId,
		/** dealRecord 开仓成交的 tradeId */
		String openTradeId,
		/** dealRecord 平仓成交的 tradeId */
		String closeTradeId,
		/** 合约ID（冗余展示字段，落库时从 dealRecord 拷贝） */
		String contractId,
		PositionDirectionEnum direction,
		double volume,
		double openPrice,
		double closePrice,
		long openTimestamp,
		long closeTimestamp,
		double profit,
		double transactionFee,
		/** 多周期视角观察 */
		List<ReviewPerspective> perspectives,
		/** 正/反例判定 */
		Verdict verdict,
		/** 开仓理由 */
		String openReason,
		/** 平仓理由 */
		String closeReason,
		/** 预设+自定义标签 */
		List<String> tags,
		/** 总结正文（大模型起草，用户确认后定稿） */
		String summary,
		SummaryStatus summaryStatus,
		long createdAt,
		long updatedAt) {

}
