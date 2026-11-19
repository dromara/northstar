package org.dromara.northstar.app.rl;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;

import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.common.model.rl.RLAnalysisProviderVO;
import org.dromara.northstar.common.model.rl.RLTokenUsage;
import org.dromara.northstar.copilot.llm.LlmChatClientFactory;
import org.dromara.northstar.copilot.llm.LlmProvider;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.client.RestClient;

@Component
public class RLAnalysisModelGateway implements RLAnalysisGateway {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
	private static final Duration CATALOG_READ_TIMEOUT = Duration.ofSeconds(30);

	private final RestClient.Builder restClientBuilder;
	private final Function<String, String> environment;

	@Autowired
	public RLAnalysisModelGateway(RestClient.Builder restClientBuilder) {
		this(restClientBuilder, System::getenv);
	}

	RLAnalysisModelGateway(RestClient.Builder restClientBuilder, Function<String, String> environment) {
		this.restClientBuilder = restClientBuilder;
		this.environment = environment;
	}

	@Override
	public RLAnalysisCapabilityVO capability() {
		List<RLAnalysisProviderVO> providers = availableProviders();
		String configuredDefault = environment.apply("NS_RL_AI_PROVIDER");
		String defaultProvider = providers.stream()
				.filter(p -> p.getProvider().equalsIgnoreCase(configuredDefault))
				.map(RLAnalysisProviderVO::getProvider)
				.findFirst()
				.orElse(providers.isEmpty() ? null : providers.get(0).getProvider());
		return RLAnalysisCapabilityVO.builder().defaultProvider(defaultProvider).providers(providers).build();
	}

	@Override
	public RLAnalysisModelCatalogVO listModels(String providerName) {
		LlmProvider provider = availableProvider(providerName);
		String configuredModel = resolveModel(provider);
		try {
			HttpClient httpClient = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
			JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
			requestFactory.setReadTimeout(CATALOG_READ_TIMEOUT);
			String body = restClientBuilder.requestFactory(requestFactory).build().get()
					.uri(provider.getBaseUrl() + "/models")
					.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey(provider))
					.retrieve()
					.body(String.class);
			JSONArray data = body == null ? null : JSON.parseObject(body).getJSONArray("data");
			LinkedHashSet<String> models = new LinkedHashSet<>();
			models.add(configuredModel);
			if (data != null) {
				data.stream().map(JSONObject.class::cast).map(item -> item.getString("id"))
						.filter(id -> id != null && !id.isBlank()).forEach(models::add);
			}
			return RLAnalysisModelCatalogVO.builder().provider(provider.name())
					.configuredModel(configuredModel).models(new ArrayList<>(models)).build();
		} catch (Exception e) {
			return RLAnalysisModelCatalogVO.builder().provider(provider.name())
					.configuredModel(configuredModel).models(List.of(configuredModel)).fallback(true)
					.warning("模型目录查询失败，已回退到当前配置模型").build();
		}
	}

	@Override
	public Completion complete(String providerName, String model, String systemPrompt, String userPrompt,
			Duration readTimeout, String reasoningEffort) {
		return callModel(providerName, model, systemPrompt, userPrompt, readTimeout, reasoningEffort, List.of());
	}

	@Override
	public Completion completeWithTools(String providerName, String model, String systemPrompt, String userPrompt,
			Duration readTimeout, String reasoningEffort, ToolCallback... toolCallbacks) {
		Assert.notEmpty(toolCallbacks, "工具列表不能为空");
		return callModel(providerName, model, systemPrompt, userPrompt, readTimeout, reasoningEffort,
				List.of(toolCallbacks));
	}

	private Completion callModel(String providerName, String model, String systemPrompt, String userPrompt,
			Duration readTimeout, String reasoningEffort, List<ToolCallback> toolCallbacks) {
		ChatClient.ChatClientRequestSpec spec = requestSpec(providerName, model, systemPrompt, userPrompt,
				readTimeout, reasoningEffort, toolCallbacks);
		ChatResponse response = spec.call().chatResponse();
		Assert.notNull(response, "大模型未返回响应");
		Assert.notNull(response.getResult(), "大模型未返回有效结果");
		String content = response.getResult().getOutput().getText();
		Assert.hasText(content, "大模型未返回有效内容");
		return new Completion(content, usageOf(response), reasoningOf(response));
	}

	@Override
	public Completion completeStream(String providerName, String model, String systemPrompt, String userPrompt,
			Duration readTimeout, String reasoningEffort, StreamListener listener) {
		ChatClient.ChatClientRequestSpec spec = requestSpec(providerName, model, systemPrompt, userPrompt,
				readTimeout, reasoningEffort, List.of());
		StringBuilder content = new StringBuilder();
		StringBuilder reasoning = new StringBuilder();
		AtomicReference<RLTokenUsage> lastUsage = new AtomicReference<>();
		// 读超时按块间不活动计算：深度思考模型持续输出推理块时不触发，真正卡死仍会被超时终止
		spec.stream().chatResponse().doOnNext(chunk -> {
			RLTokenUsage usage = usageOf(chunk);
			if (usage != null) {
				lastUsage.set(usage);
			}
			if (chunk.getResult() == null || chunk.getResult().getOutput() == null) {
				return;
			}
			String delta = chunk.getResult().getOutput().getText();
			if (delta != null && !delta.isEmpty()) {
				content.append(delta);
				listener.onContent(delta);
			}
			String reasoningDelta = reasoningOf(chunk);
			if (reasoningDelta != null && !reasoningDelta.isEmpty()) {
				reasoning.append(reasoningDelta);
				listener.onReasoning(reasoningDelta);
			}
		}).blockLast();
		Assert.isTrue(!content.isEmpty(), "大模型未返回有效内容");
		return new Completion(content.toString(), lastUsage.get(),
				reasoning.isEmpty() ? null : reasoning.toString());
	}

	private ChatClient.ChatClientRequestSpec requestSpec(String providerName, String model, String systemPrompt,
			String userPrompt, Duration readTimeout, String reasoningEffort, List<ToolCallback> toolCallbacks) {
		LlmProvider provider = availableProvider(providerName);
		Assert.hasText(model, "模型不能为空");
		Assert.notNull(readTimeout, "超时时间不能为空");
		ChatClient client = ChatClient.create(LlmChatClientFactory.createChatModel(
				provider, apiKey(provider), model, null, readTimeout, 0, reasoningEffort));
		ChatClient.ChatClientRequestSpec spec = client.prompt().system(systemPrompt).user(userPrompt);
		if (!toolCallbacks.isEmpty()) {
			spec = spec.toolCallbacks(toolCallbacks);
		}
		return spec;
	}

	/** 深度思考模型的思考过程：Spring AI 将平台返回的 reasoning_content 放入消息 metadata */
	private static String reasoningOf(ChatResponse response) {
		if (response.getResult() == null || !(response.getResult().getOutput() instanceof AssistantMessage message)
				|| message.getMetadata() == null) {
			return null;
		}
		return message.getMetadata().entrySet().stream()
				.filter(entry -> "reasoningContent".equalsIgnoreCase(entry.getKey())
						|| "reasoning_content".equalsIgnoreCase(entry.getKey()))
				.map(entry -> String.valueOf(entry.getValue()))
				.filter(value -> !value.isBlank() && !"null".equals(value))
				.findFirst().orElse(null);
	}

	private static RLTokenUsage usageOf(ChatResponse response) {
		Usage usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
		if (usage == null || usage.getTotalTokens() == null) {
			return null;
		}
		return RLTokenUsage.builder()
				.promptTokens(usage.getPromptTokens())
				.completionTokens(usage.getCompletionTokens())
				.totalTokens(usage.getTotalTokens())
				.build();
	}

	private List<RLAnalysisProviderVO> availableProviders() {
		List<RLAnalysisProviderVO> result = new ArrayList<>();
		for (LlmProvider provider : LlmProvider.values()) {
			if (apiKey(provider) != null) {
				result.add(RLAnalysisProviderVO.builder().provider(provider.name())
						.displayName(provider.getDisplayName()).defaultModel(provider.getDefaultModel())
						.configuredModel(resolveModel(provider)).build());
			}
		}
		return result;
	}

	private LlmProvider availableProvider(String providerName) {
		Assert.hasText(providerName, "大模型平台不能为空");
		LlmProvider provider;
		try {
			provider = LlmProvider.valueOf(providerName.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException("不支持的大模型平台: " + providerName);
		}
		Assert.isTrue(apiKey(provider) != null,
				"未配置 API Key，请设置环境变量 " + provider.getApiKeyEnv());
		return provider;
	}

	private String apiKey(LlmProvider provider) {
		String value = environment.apply(provider.getApiKeyEnv());
		return value == null || value.isBlank() ? null : value;
	}

	private String resolveModel(LlmProvider provider) {
		String value = environment.apply(provider.getModelEnv());
		return value == null || value.isBlank() ? provider.getDefaultModel() : value;
	}
}
