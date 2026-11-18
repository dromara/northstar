package org.dromara.northstar.common.model.review;

/**
 * 智能总结（策略蒸馏）请求
 */
public record StrategyDistillRequest(
		String accountId,
		/** 大模型平台（LlmProvider 名） */
		String provider,
		/** 模型名（可空，缺省用平台默认） */
		String model) {

}
