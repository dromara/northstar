package org.dromara.northstar.app.mcp.tool;

import java.util.Arrays;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpAssertCommand;
import org.dromara.northstar.app.mcp.model.McpSmartStrategyUpdateCommand;
import org.dromara.northstar.app.mcp.model.McpStrategyDistillCommand;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpIndicatorSemantics;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.rl.RLAnalysisService;
import org.dromara.northstar.common.model.review.LlmProviderVO;
import org.dromara.northstar.copilot.llm.LlmProvider;
import org.dromara.northstar.review.SmartStrategyService;
import org.dromara.northstar.review.llm.ReviewLlmService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class SmartStrategyMcpTools {

	private final SmartStrategyService strategyService;
	private final ReviewLlmService llmService;
	private final RLAnalysisService analysisService;
	private final McpToolExecutor executor;

	public SmartStrategyMcpTools(SmartStrategyService strategyService, ReviewLlmService llmService,
			RLAnalysisService analysisService, McpToolExecutor executor) {
		this.strategyService = strategyService;
		this.llmService = llmService;
		this.analysisService = analysisService;
		this.executor = executor;
	}

	@McpTool(name = "northstar_ai_strategy_list", description = "查询 AI 策略摘要列表，不含案例快照全文",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult list(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_ai_strategy_list", McpScope.READ, "strategies", strategyService::list);
	}

	@McpTool(name = "northstar_ai_strategy_get", description = "查询 AI 策略提示词、启用状态和全部案例快照",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult get(McpSyncRequestContext context, @McpToolParam(description = "策略 ID") String id) {
		return executor.execute(context, "northstar_ai_strategy_get", McpScope.READ, id,
				() -> strategyService.get(McpValidation.requireText(id, "id")));
	}

	@McpTool(name = "northstar_ai_strategy_distill", description = "调用大模型将账户全部已判定复盘批注蒸馏为 AI 策略并保存",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult distill(McpSyncRequestContext context,
			@McpToolParam(description = "策略蒸馏参数") McpStrategyDistillCommand request) {
		return executor.execute(context, "northstar_ai_strategy_distill", McpScope.WRITE,
				request == null ? "unknown" : request.accountId(), () -> {
					if (request == null) {
						throw McpToolException.invalidArgument("request 不能为空");
					}
					return llmService.distillStrategy(request.toRequest());
				});
	}

	@McpTool(name = "northstar_ai_strategy_update", description = "修改 AI 策略名称、提示词或启用状态",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult update(McpSyncRequestContext context,
			@McpToolParam(description = "策略 ID") String id,
			@McpToolParam(description = "需要修改的字段") McpSmartStrategyUpdateCommand request) {
		return executor.execute(context, "northstar_ai_strategy_update", McpScope.WRITE, id, () -> {
			McpValidation.requireText(id, "id");
			if (request == null) {
				throw McpToolException.invalidArgument("request 不能为空");
			}
			return strategyService.update(id, request.toRequest());
		});
	}

	@McpTool(name = "northstar_ai_strategy_delete", description = "删除 AI 策略及其案例快照",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult delete(McpSyncRequestContext context, @McpToolParam(description = "策略 ID") String id) {
		return executor.execute(context, "northstar_ai_strategy_delete", McpScope.WRITE, id, () -> {
			strategyService.delete(McpValidation.requireText(id, "id"));
			return null;
		});
	}

	@McpTool(name = "northstar_ai_assert_entry", description = "调用大模型结合当下图表、指标、账户状态和 AI 策略进行入场分析；仅供一次性参考，不下单、不落库。" + McpIndicatorSemantics.DESCRIPTION,
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = true))
	public CallToolResult assertEntry(McpSyncRequestContext context,
			@McpToolParam(description = "入场分析参数") McpAssertCommand request) {
		return executor.execute(context, "northstar_ai_assert_entry", McpScope.WRITE,
				request == null ? "unknown" : request.contractId(), () -> {
					if (request == null) {
						throw McpToolException.invalidArgument("request 不能为空");
					}
					return llmService.assertEntry(request.toRequest());
				});
	}

	@McpTool(name = "northstar_llm_providers", description = "查询大模型平台可用性和默认模型，不返回 API Key",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult providers(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_llm_providers", McpScope.READ, "llm",
				() -> Arrays.stream(LlmProvider.values())
						.map(provider -> new LlmProviderVO(provider.name(), provider.getDisplayName(),
								provider.isAvailable(), provider.getDefaultModel()))
						.toList());
	}

	@McpTool(name = "northstar_llm_models", description = "查询指定大模型平台的模型目录，失败时回退默认模型",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = true))
	public CallToolResult models(McpSyncRequestContext context,
			@McpToolParam(description = "大模型平台名") String provider) {
		return executor.execute(context, "northstar_llm_models", McpScope.READ, provider,
				() -> analysisService.models(McpValidation.requireText(provider, "provider")));
	}
}
