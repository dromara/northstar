package org.dromara.northstar.common.model.review;

/**
 * 智能策略摘要（列表视图，不含案例快照全文）
 */
public record SmartStrategyVO(
		String id,
		String name,
		String accountId,
		boolean enabled,
		int caseCount,
		String provider,
		long createdAt,
		long updatedAt) {

	public static SmartStrategyVO of(SmartStrategy strategy) {
		return new SmartStrategyVO(strategy.id(), strategy.name(), strategy.accountId(), strategy.enabled(),
				strategy.cases() == null ? 0 : strategy.cases().size(), strategy.provider(),
				strategy.createdAt(), strategy.updatedAt());
	}
}
