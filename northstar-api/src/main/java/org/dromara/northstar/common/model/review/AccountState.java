package org.dromara.northstar.common.model.review;

import java.util.List;

/**
 * 账户状态快照（断言输入）
 */
public record AccountState(
		/** 可用资金 */
		double available,
		/** 当日盈亏（平仓盈亏 + 持仓盈亏） */
		double todayProfit,
		/** 当前持仓 */
		List<PositionBrief> positions) {

}
