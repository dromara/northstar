package org.dromara.northstar.app.rl;

import java.time.Duration;

import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.common.model.rl.RLTokenUsage;

public interface RLAnalysisGateway {

	RLAnalysisCapabilityVO capability();

	RLAnalysisModelCatalogVO listModels(String provider);

	Completion complete(String provider, String model, String systemPrompt, String userPrompt, Duration timeout,
			String reasoningEffort);

	/**
	 * 单次大模型调用结果：正文内容、该次调用的 token 消耗与思考过程（平台返回 reasoning_content 时非空）
	 */
	record Completion(String content, RLTokenUsage usage, String reasoningContent) {
	}
}
