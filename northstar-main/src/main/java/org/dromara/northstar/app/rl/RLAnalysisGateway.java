package org.dromara.northstar.app.rl;

import java.time.Duration;

import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.common.model.rl.RLTokenUsage;
import org.springframework.ai.tool.ToolCallback;

public interface RLAnalysisGateway {

	RLAnalysisCapabilityVO capability();

	RLAnalysisModelCatalogVO listModels(String provider);

	Completion complete(String provider, String model, String systemPrompt, String userPrompt, Duration timeout,
			String reasoningEffort);

	/** 流式调用：逐块回调正文与思考增量，返回聚合结果（token 取自最后一个携带 usage 的块） */
	Completion completeStream(String provider, String model, String systemPrompt, String userPrompt,
			Duration timeout, String reasoningEffort, StreamListener listener);

	/** 带 function calling 的调用：模型可决定调用给定工具，工具在服务端执行 */
	Completion completeWithTools(String provider, String model, String systemPrompt, String userPrompt,
			Duration timeout, String reasoningEffort, ToolCallback... toolCallbacks);

	/** 流式增量监听：delta 为单次增量子串，调用方负责拼接 */
	interface StreamListener {
		void onContent(String delta);

		void onReasoning(String delta);
	}

	/**
	 * 单次大模型调用结果：正文内容、该次调用的 token 消耗与思考过程（平台返回 reasoning_content 时非空）
	 */
	record Completion(String content, RLTokenUsage usage, String reasoningContent) {
	}
}
