package org.dromara.northstar.app.restful;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.dromara.northstar.app.rl.RLAnalysisService;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.StringValue;
import org.dromara.northstar.common.model.review.AssertRequest;
import org.dromara.northstar.common.model.review.ChartContextVO;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.LlmProviderVO;
import org.dromara.northstar.common.model.review.Outcome;
import org.dromara.northstar.common.model.review.ReviewNote;
import org.dromara.northstar.common.model.review.ReviewNoteDTO;
import org.dromara.northstar.common.model.review.ReviewRecordVO;
import org.dromara.northstar.common.model.review.ReviewState;
import org.dromara.northstar.common.model.review.SmartStrategy;
import org.dromara.northstar.common.model.review.SmartStrategyUpdateDTO;
import org.dromara.northstar.common.model.review.SmartStrategyVO;
import org.dromara.northstar.common.model.review.StrategyDistillRequest;
import org.dromara.northstar.common.model.review.SummaryDraftRequest;
import org.dromara.northstar.common.model.review.SummaryStatus;
import org.dromara.northstar.common.model.rl.RLAnalysisModelCatalogVO;
import org.dromara.northstar.copilot.llm.LlmProvider;
import org.dromara.northstar.review.ChartContextService;
import org.dromara.northstar.review.ReviewNoteService;
import org.dromara.northstar.review.SmartStrategyService;
import org.dromara.northstar.review.llm.ReviewLlmService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.alibaba.fastjson2.JSON;

/**
 * 智能手工交易（复盘 + 经验蒸馏 + 入场断言）接口。
 * 大模型只做记录、总结与提示，不提供任何下单能力。
 */
@RequestMapping("northstar/review")
@RestController
public class ReviewController {

	@Autowired
	private ReviewNoteService noteService;

	@Autowired
	private ChartContextService chartContextService;

	@Autowired
	private SmartStrategyService strategyService;

	@Autowired
	private ReviewLlmService llmService;

	@Autowired
	private RLAnalysisService analysisService;

	/**
	 * 复盘记录列表（dealRecord ⋈ ReviewNote 合并视图）
	 */
	@GetMapping("records")
	public List<ReviewRecordVO> listRecords(String accountId, String contractId, Outcome outcome,
			ReviewState reviewState, String tag, Long fromTime, Long toTime) {
		return noteService.listRecords(accountId, contractId, outcome, reviewState, tag, fromTime, toTime);
	}

	/**
	 * 指定回合的图表上下文（K线序列 + 指标序列，供前端图表与大模型共用口径）。
	 * indicators 为 IndicatorSpec 的 JSON 数组字符串（来自图表偏好预设）。
	 * openTimestamp/closeTimestamp 可空，用于成交号跨交易日重复时消歧。
	 */
	@GetMapping("record/chart-context")
	public ChartContextVO chartContext(String accountId, String openTradeId, String closeTradeId,
			String interval, String indicators, Integer contextBefore, Integer contextAfter,
			Long openTimestamp, Long closeTimestamp) {
		List<IndicatorSpec> specs;
		try {
			specs = indicators == null || indicators.isBlank()
					? List.of()
					: JSON.parseArray(indicators, IndicatorSpec.class);
		} catch (Exception e) {
			throw new IllegalArgumentException("指标规格参数不是合法的 JSON 数组");
		}
		return chartContextService.chartContext(accountId, openTradeId, closeTradeId,
				Interval.fromAlias(interval), specs,
				contextBefore == null ? 0 : contextBefore,
				contextAfter == null ? 0 : contextAfter,
				openTimestamp, closeTimestamp);
	}

	/**
	 * 批注详情
	 */
	@GetMapping("note/{id}")
	public ReviewNote getNote(@PathVariable String id) {
		return noteService.getNote(id);
	}

	/**
	 * 保存/更新批注（幂等：同关联键重复提交为更新）
	 */
	@PutMapping("note")
	public ReviewNote saveNote(@RequestBody ReviewNoteDTO dto) {
		return noteService.saveNote(dto);
	}

	/**
	 * LLM 起草总结（SSE 流式；事件：chunk / done / error）
	 */
	@PostMapping(value = "note/{id}/summary", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter draftSummary(@PathVariable String id, @RequestBody SummaryDraftRequest request) {
		SseEmitter emitter = new SseEmitter(Duration.ofMinutes(10).toMillis());
		llmService.draftSummary(id, request, emitter);
		return emitter;
	}

	/**
	 * 确认总结（可附带用户修改稿，→ CONFIRMED）
	 */
	@PostMapping("note/{id}/confirm")
	public ReviewNote confirmSummary(@PathVariable String id, @RequestBody StringValue summary) {
		Assert.hasText(summary.getValue(), "总结内容不能为空");
		return noteService.updateSummary(id, summary.getValue(), SummaryStatus.CONFIRMED);
	}

	/**
	 * AI策略列表（摘要，不含案例快照全文）
	 */
	@GetMapping("strategies")
	public List<SmartStrategyVO> listStrategies() {
		return strategyService.list();
	}

	/**
	 * AI策略详情（含提示词与全部案例快照）
	 */
	@GetMapping("strategy/{id}")
	public SmartStrategy getStrategy(@PathVariable String id) {
		return strategyService.get(id);
	}

	/**
	 * 智能总结：按账号蒸馏生成策略（SSE 流式；事件：chunk / done / error）
	 */
	@PostMapping(value = "strategy/distill", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter distillStrategy(@RequestBody StrategyDistillRequest request) {
		SseEmitter emitter = new SseEmitter(Duration.ofMinutes(15).toMillis());
		llmService.distillStrategy(request, emitter);
		return emitter;
	}

	/**
	 * 修改策略（名称/提示词/启用状态）
	 */
	@PutMapping("strategy/{id}")
	public SmartStrategy updateStrategy(@PathVariable String id, @RequestBody SmartStrategyUpdateDTO dto) {
		return strategyService.update(id, dto);
	}

	/**
	 * 删除策略（案例快照随策略一并删除）
	 */
	@DeleteMapping("strategy/{id}")
	public void deleteStrategy(@PathVariable String id) {
		strategyService.delete(id);
	}

	/**
	 * 触发AI行情分析（SSE 流式；事件：chunk / done / error）。仅提示不下单。
	 */
	@PostMapping(value = "assert", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter assertEntry(@RequestBody AssertRequest request) {
		SseEmitter emitter = new SseEmitter(Duration.ofMinutes(10).toMillis());
		llmService.assertEntry(request, emitter);
		return emitter;
	}

	/**
	 * 大模型平台可选项（供总结/蒸馏/断言入口的平台下拉）
	 */
	@GetMapping("llm/providers")
	public List<LlmProviderVO> listProviders() {
		return Arrays.stream(LlmProvider.values())
				.map(provider -> new LlmProviderVO(provider.name(), provider.getDisplayName(),
						provider.isAvailable(), provider.getDefaultModel()))
				.toList();
	}

	/**
	 * 大模型模型目录（供总结/蒸馏入口的模型下拉；目录查询失败时回退平台默认模型）
	 */
	@GetMapping("llm/providers/{provider}/models")
	public RLAnalysisModelCatalogVO listModels(@PathVariable String provider) {
		return analysisService.models(provider);
	}
}
