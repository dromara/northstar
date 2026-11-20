package org.dromara.northstar.common.model.review;

/**
 * AI策略修改请求
 */
public record SmartStrategyUpdateDTO(
		String name,
		String prompt,
		Boolean enabled) {

}
