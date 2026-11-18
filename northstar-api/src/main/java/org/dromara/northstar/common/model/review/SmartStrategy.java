package org.dromara.northstar.common.model.review;

import java.util.List;

/**
 * 智能策略：「智能总结」的蒸馏产物。
 * 由 LLM 策略提示词 + 生成时冻结的案例快照 + 启用状态构成，独立存续于来源账户。
 */
public record SmartStrategy(
		String id,
		/** 策略名称（默认按来源账号与生成时间命名，可修改） */
		String name,
		/** 来源交易账号（仅元信息；账号移除不影响策略存续） */
		String accountId,
		/** LLM 蒸馏的策略提示词（用户可修改调整） */
		String prompt,
		/** 启用/禁用（禁用的策略不参与断言等引用） */
		boolean enabled,
		/** 生成时的原始交易记录快照 */
		List<StrategyCase> cases,
		/** 蒸馏所用大模型平台 */
		String provider,
		long createdAt,
		long updatedAt) {

}
