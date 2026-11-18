package org.dromara.northstar.review.llm;

import java.time.Duration;
import java.util.function.Consumer;

import org.dromara.northstar.copilot.llm.LlmProvider;

/**
 * 复盘大模型调用网关：统一封装三个用例（总结起草/策略蒸馏/入场断言）的模型访问，
 * 便于测试替身替换。
 */
public interface ReviewLlmGateway {

	/**
	 * 非流式调用
	 */
	Completion complete(LlmProvider provider, String model, String systemPrompt, String userPrompt, Duration timeout);

	/**
	 * 流式调用：逐块回调正文增量，返回聚合结果
	 */
	Completion completeStream(LlmProvider provider, String model, String systemPrompt, String userPrompt,
			Duration timeout, Consumer<String> contentListener);

	/**
	 * 单次大模型调用结果
	 */
	record Completion(String content) {
	}
}
