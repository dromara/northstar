package org.dromara.northstar.common.model.review;

/**
 * 大模型平台可选项
 */
public record LlmProviderVO(
		String name,
		String displayName,
		boolean available,
		String defaultModel) {

}
