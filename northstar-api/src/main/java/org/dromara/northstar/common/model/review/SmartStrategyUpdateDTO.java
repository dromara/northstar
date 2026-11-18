package org.dromara.northstar.common.model.review;

/**
 * 智能策略修改请求
 */
public record SmartStrategyUpdateDTO(
		String name,
		String prompt,
		Boolean enabled) {

}
