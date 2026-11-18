package org.dromara.northstar.review.llm;

import java.time.Duration;
import java.util.function.Consumer;

import org.dromara.northstar.copilot.llm.LlmChatClientFactory;
import org.dromara.northstar.copilot.llm.LlmProvider;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * 基于 Spring AI 的 {@link ReviewLlmGateway} 实现，复用 Copilot 的
 * {@link LlmChatClientFactory}（OpenAI 兼容协议接入各平台）。
 */
@Component
public class SpringAiReviewLlmGateway implements ReviewLlmGateway {

	@Override
	public Completion complete(LlmProvider provider, String model, String systemPrompt, String userPrompt,
			Duration timeout) {
		String content = requestSpec(provider, model, systemPrompt, userPrompt, timeout)
				.call()
				.content();
		Assert.hasText(content, "大模型未返回有效内容");
		return new Completion(content);
	}

	@Override
	public Completion completeStream(LlmProvider provider, String model, String systemPrompt, String userPrompt,
			Duration timeout, Consumer<String> contentListener) {
		StringBuilder content = new StringBuilder();
		requestSpec(provider, model, systemPrompt, userPrompt, timeout)
				.stream()
				.content()
				.doOnNext(delta -> {
					if(delta != null && !delta.isEmpty()) {
						content.append(delta);
						contentListener.accept(delta);
					}
				})
				.blockLast();
		Assert.isTrue(!content.isEmpty(), "大模型未返回有效内容");
		return new Completion(content.toString());
	}

	private ChatClient.ChatClientRequestSpec requestSpec(LlmProvider provider, String model, String systemPrompt,
			String userPrompt, Duration timeout) {
		Assert.notNull(provider, "大模型平台不能为空");
		String resolvedModel = model == null || model.isBlank() ? provider.resolveModel() : model;
		ChatClient client = ChatClient.create(LlmChatClientFactory.createChatModel(
				provider, provider.resolveApiKey(), resolvedModel, null, timeout, 0, null));
		return client.prompt().system(systemPrompt).user(userPrompt);
	}
}
