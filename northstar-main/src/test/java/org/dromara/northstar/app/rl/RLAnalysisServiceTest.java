package org.dromara.northstar.app.rl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.dromara.northstar.common.model.rl.RLAIAnalysisReport;
import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisChatRequest;
import org.dromara.northstar.common.model.rl.RLAnalysisFeedback;
import org.dromara.northstar.common.model.rl.RLAnalysisMessage;
import org.dromara.northstar.common.model.rl.RLAnalysisProviderVO;
import org.dromara.northstar.common.model.rl.RLAnalysisRequest;
import org.dromara.northstar.common.model.rl.RLParameterSuggestion;
import org.dromara.northstar.common.model.rl.RLRoundMetrics;
import org.dromara.northstar.common.model.rl.RLSuggestionFeedbackRequest;
import org.dromara.northstar.common.model.rl.RLTokenUsage;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDetailVO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@ExtendWith(MockitoExtension.class)
@org.mockito.junit.jupiter.MockitoSettings(strictness = org.mockito.quality.Strictness.LENIENT)
class RLAnalysisServiceTest {

	@Mock
	RLTrainingService trainingService;
	@Mock
	RLAnalysisGateway gateway;

	RLAnalysisService service;
	RLTrainingTaskRecord record;

	@BeforeEach
	void setUp() {
		service = new RLAnalysisService();
		service.trainingService = trainingService;
		service.gateway = gateway;
		record = RLTrainingTaskRecord.builder().taskId("task-1").metrics(new ArrayList<>(List.of(
				RLRoundMetrics.builder().round(1).avgReward(0.1).build(),
				RLRoundMetrics.builder().round(2).avgReward(0.2).evalStatus("COMPLETED").evalWinRate(0.55).build(),
				RLRoundMetrics.builder().round(3).avgReward(0.3).build())))
				.analysisHistory(new ArrayList<>()).analysisMessages(new ArrayList<>())
				.analysisFeedback(new ArrayList<>()).build();
		when(gateway.capability()).thenReturn(capability());
		when(trainingService.detail("task-1")).thenAnswer(_ -> detail());
		doAnswer(invocation -> {
			Consumer<RLTrainingTaskRecord> updater = invocation.getArgument(1);
			updater.accept(record);
			return null;
		}).when(trainingService).updateAnalysisState(eq("task-1"), any());
	}

	@Test
	void generateUsesLatestRoundAndPersistsImmutableReport() {
		when(gateway.complete(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion(validReport(), usage(), "推理：样本有限，置信度需降低"));

		RLAIAnalysisReport report = service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").build());

		assertEquals(3, report.getBasedOnRound(), "仅允许对最新轮次分析");
		assertEquals(64, report.getInputHash().length());
		assertEquals("READY", report.getStatus());
		assertEquals("KIMI", report.getProvider());
		assertEquals(600, report.getUsage().getTotalTokens());
		assertEquals("推理：样本有限，置信度需降低", report.getReasoningContent(), "思考过程随报告持久化");
		assertSame(report, record.getAiAnalysis());
		assertEquals(1, record.getAnalysisHistory().size());
		assertEquals("lr", report.getSuggestions().get(0).getParameter());
	}

	@Test
	void generateRejectsNonLatestRound() {
		assertThrows(IllegalArgumentException.class, () -> service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").round(2).build()));
		verify(gateway, never()).complete(any(), any(), any(), any(), any(), any());
	}

	@Test
	void generateRejectsAlreadyAnalyzedRound() {
		record.setAnalysisHistory(new ArrayList<>(List.of(
				RLAIAnalysisReport.builder().analysisId("old").basedOnRound(3).build())));

		assertThrows(IllegalArgumentException.class, () -> service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").build()));
		verify(gateway, never()).complete(any(), any(), any(), any(), any(), any());
	}

	@Test
	void generateStreamingEmitsProgressAndFinalReport() throws Exception {
		when(gateway.completeStream(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any(), any()))
				.thenAnswer(inv -> {
					RLAnalysisGateway.StreamListener listener = inv.getArgument(6);
					listener.onContent("{\"summary\":\"部分");
					listener.onReasoning("先分析趋势…");
					listener.onContent("报告\"}");
					return new RLAnalysisGateway.Completion(validReport(), usage(), "思考：趋势向好");
				});
		List<Object> payloads = new java.util.concurrent.CopyOnWriteArrayList<>();
		CountDownLatch completed = new CountDownLatch(1);
		SseEmitter emitter = new SseEmitter(60_000L) {
			@Override
			public void send(SseEmitter.SseEventBuilder builder) {
				builder.build().forEach(data -> payloads.add(data.getData()));
			}

			@Override
			public void complete() {
				completed.countDown();
				super.complete();
			}
		};

		service.generateStreaming("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").build(), emitter);

		assertTrue(completed.await(5, TimeUnit.SECONDS), "流式生成应在限时内完成");
		assertTrue(payloads.stream().anyMatch(p -> String.valueOf(p).contains("部分")), "应推送正文增量");
		assertTrue(payloads.stream().anyMatch(p -> String.valueOf(p).contains("先分析趋势")), "应推送思考增量");
		assertTrue(payloads.stream().anyMatch(p -> String.valueOf(p).contains("analysisId")), "完成时应推送最终报告");
		assertNotNull(record.getAiAnalysis());
	}

	@Test
	void generatePassesReasoningEffortAndReportTimeout() {
		when(gateway.complete(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion(validReport(), usage(), null));
		ArgumentCaptor<Duration> timeout = ArgumentCaptor.forClass(Duration.class);
		ArgumentCaptor<String> effort = ArgumentCaptor.forClass(String.class);

		service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").reasoningEffort("HIGH").build());

		verify(gateway).complete(any(), any(), anyString(), anyString(), timeout.capture(), effort.capture());
		assertEquals(600, timeout.getValue().getSeconds(), "报告生成使用 600 秒读超时");
		assertEquals("high", effort.getValue(), "推理强度归一化后下发");
	}

	@Test
	void invalidReasoningEffortIsRejectedBeforeModelCall() {
		assertThrows(IllegalArgumentException.class, () -> service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").reasoningEffort("ultra").build()));
		assertThrows(IllegalArgumentException.class, () -> service.chat("task-1", RLAnalysisChatRequest.builder()
				.message("test").provider("KIMI").model("kimi-test").reasoningEffort("max").build()));
		verify(gateway, never()).complete(any(), any(), any(), any(), any(), any());
	}

	@Test
	void generateFeedbackFromSuggestionInvokesToolAndPersists() {
		record.setAiAnalysis(RLAIAnalysisReport.builder().analysisId("analysis-1").provider("KIMI")
				.model("kimi-test").suggestions(List.of(RLParameterSuggestion.builder().parameter("lr")
						.suggestedValue(0.0005).reason("降低更新波动").expectedMetric("loss").risk("收敛变慢")
						.scope("NEXT_TASK").build()))
				.build());
		when(gateway.completeWithTools(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any(), any()))
				.thenAnswer(inv -> {
					ToolCallback tool = inv.getArgument(6);
					tool.call("""
							{"suggestion":"降低学习率至 0.0005，降低更新波动","parameter":"lr",
							"suggestedValue":0.0005,"effectiveRound":4}
							""");
					return new RLAnalysisGateway.Completion("已创建", usage(), null);
				});

		RLTrainingTaskDetailVO result = service.generateFeedbackFromSuggestion("task-1",
				RLSuggestionFeedbackRequest.builder().analysisId("analysis-1").suggestionIndex(0).build());

		assertEquals(1, record.getAnalysisFeedback().size());
		RLAnalysisFeedback feedback = result.getAnalysisFeedback().get(0);
		assertEquals("PENDING", feedback.getDecision());
		assertEquals("lr", feedback.getParameter());
		assertEquals(0.0005, feedback.getSuggestedValue());
		assertEquals(4, feedback.getEffectiveRound());
		assertTrue(feedback.getSuggestion().contains("降低学习率"));
	}

	@Test
	void generateFeedbackUsesOuterSelectionWhenProvided() {
		record.setAiAnalysis(RLAIAnalysisReport.builder().analysisId("analysis-1").provider("KIMI")
				.model("kimi-test").suggestions(List.of(RLParameterSuggestion.builder().parameter("lr")
						.suggestedValue(0.0005).reason("r").expectedMetric("loss").risk("risk")
						.scope("NEXT_TASK").build()))
				.build());
		when(gateway.completeWithTools(any(), any(), anyString(), anyString(), any(), any(), any()))
				.thenAnswer(inv -> {
					ToolCallback tool = inv.getArgument(6);
					tool.call("{\"suggestion\":\"降低学习率\"}");
					return new RLAnalysisGateway.Completion("已创建", null, null);
				});

		service.generateFeedbackFromSuggestion("task-1", RLSuggestionFeedbackRequest.builder()
				.analysisId("analysis-1").suggestionIndex(0)
				.provider("DEEPSEEK").model("deepseek-test").reasoningEffort("low").build());

		verify(gateway).completeWithTools(eq("DEEPSEEK"), eq("deepseek-test"), anyString(), anyString(), any(),
				eq("low"), any());
	}

	@Test
	void generateFeedbackFailsWhenToolNotInvoked() {
		record.setAiAnalysis(RLAIAnalysisReport.builder().analysisId("analysis-1").provider("KIMI")
				.model("kimi-test").suggestions(List.of(RLParameterSuggestion.builder().parameter("lr")
						.suggestedValue(0.0005).reason("r").expectedMetric("loss").risk("risk")
						.scope("NEXT_TASK").build()))
				.build());
		when(gateway.completeWithTools(any(), any(), anyString(), anyString(), any(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion("只回复文本不调用工具", null, null));

		assertThrows(IllegalArgumentException.class, () -> service.generateFeedbackFromSuggestion("task-1",
				RLSuggestionFeedbackRequest.builder().analysisId("analysis-1").suggestionIndex(0).build()));
		assertTrue(record.getAnalysisFeedback().isEmpty(), "工具未调用时不得产生反馈记录");
	}

	@Test
	void generateFailsWhenSuggestionIndexOutOfRange() {
		record.setAiAnalysis(RLAIAnalysisReport.builder().analysisId("analysis-1").provider("KIMI")
				.model("kimi-test").suggestions(List.of()).build());

		assertThrows(IllegalArgumentException.class, () -> service.generateFeedbackFromSuggestion("task-1",
				RLSuggestionFeedbackRequest.builder().analysisId("analysis-1").suggestionIndex(3).build()));
		verify(gateway, never()).completeWithTools(any(), any(), any(), any(), any(), any(), any());
	}

	@Test
	void generatePromptContainsCrossRoundTrend() {
		when(gateway.complete(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion(validReport(), usage(), null));

		service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").build());

		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		verify(gateway).complete(any(), any(), anyString(), prompt.capture(), any(), any());
		assertTrue(prompt.getValue().contains("metricTrend"), "事实快照应包含跨轮次趋势摘要");
		assertTrue(prompt.getValue().contains("avgRewardEnd"));
		assertTrue(prompt.getValue().contains("evalWinRateEnd"), "评估趋势只取有评估结果的轮次");
	}

	@Test
	void generateRejectsMissingMetricsWithoutCallingModel() {
		record.setMetrics(new ArrayList<>());

		assertThrows(IllegalArgumentException.class, () -> service.generate("task-1",
				RLAnalysisRequest.builder().provider("KIMI").model("kimi-test").build()));
		verify(gateway, never()).complete(any(), any(), any(), any(), any(), any());
	}

	@Test
	void invalidReportJsonIsNotPersisted() {
		when(gateway.complete(any(), any(), any(), any(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion("not-json", null, null));

		assertThrows(IllegalStateException.class, () -> service.generate("task-1",
				RLAnalysisRequest.builder().provider("KIMI").model("kimi-test").build()));
		assertNull(record.getAiAnalysis());
		assertTrue(record.getAnalysisHistory().isEmpty());
	}

	@Test
	void invalidSuggestionIsRejected() {
		when(gateway.complete(any(), any(), any(), any(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion("""
						{"summary":"test","findings":[],"suggestions":[{"parameter":"lr","suggestedValue":"NaN",
						"reason":"test","expectedMetric":"loss","risk":"test","scope":"NEXT_TASK"}],
						"experimentPlan":"test","limitations":[]}
						""", null, null));

		assertThrows(IllegalArgumentException.class, () -> service.generate("task-1",
				RLAnalysisRequest.builder().provider("KIMI").model("kimi-test").build()));
		assertNull(record.getAiAnalysis());
	}

	@Test
	void chatWorksWithoutReportAndUsesFixedRoundAndRecentHistory() {
		record.setAnalysisMessages(new ArrayList<>(List.of(RLAnalysisMessage.builder()
				.messageId("old").role("ASSISTANT").content("旧回答仅是推测").build())));
		when(gateway.complete(eq("DEEPSEEK"), eq("deepseek-test"), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion("新的回答", usage(), "思考：loss 下降但样本少"));

		RLTrainingTaskDetailVO result = service.chat("task-1", RLAnalysisChatRequest.builder()
				.message("loss 下降是否说明策略有效？").provider("DEEPSEEK").model("deepseek-test").round(1).build());

		assertEquals(3, record.getAnalysisMessages().size(), "旧一条 + 新用户与 AI 两条");
		assertEquals(3, result.getAnalysisMessages().size());
		assertEquals(1, result.getAnalysisMessages().get(1).getBasedOnRound());
		assertEquals("新的回答", result.getAnalysisMessages().get(2).getContent());
		assertNull(result.getAnalysisMessages().get(2).getAnalysisId(), "问答不依赖报告");
		assertEquals(600, result.getAnalysisMessages().get(2).getUsage().getTotalTokens(), "AI 消息记录当轮 token 消耗");
		assertEquals("思考：loss 下降但样本少", result.getAnalysisMessages().get(2).getReasoningContent(),
				"思考过程随 AI 消息持久化");
		assertNull(result.getAnalysisMessages().get(1).getUsage(), "用户消息无 token 数据");
		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		verify(gateway).complete(any(), any(), anyString(), prompt.capture(), any(), any());
		assertTrue(prompt.getValue().contains("旧回答仅是推测"));
		assertTrue(prompt.getValue().contains("loss 下降是否说明策略有效"));
		assertTrue(prompt.getValue().contains("\"round\":1"));
	}

	@Test
	void chatTruncatesOverlongHistoryInPrompt() {
		record.setAnalysisMessages(new ArrayList<>(List.of(RLAnalysisMessage.builder()
				.messageId("old").role("ASSISTANT").content("长".repeat(5000)).build())));
		when(gateway.complete(any(), any(), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion("回答", null, null));

		service.chat("task-1", RLAnalysisChatRequest.builder()
				.message("test").provider("KIMI").model("kimi-test").build());

		ArgumentCaptor<String> prompt = ArgumentCaptor.forClass(String.class);
		verify(gateway).complete(any(), any(), anyString(), prompt.capture(), any(), any());
		assertFalse(prompt.getValue().contains("长".repeat(5000)), "超长历史不得整体进入 prompt");
		assertTrue(prompt.getValue().contains("内容过长已截断"));
	}

	@Test
	void chatFailureDoesNotAppendMessages() {
		when(gateway.complete(any(), any(), any(), any(), any(), any())).thenThrow(new IllegalStateException("network"));

		assertThrows(IllegalStateException.class, () -> service.chat("task-1", RLAnalysisChatRequest.builder()
				.message("test").provider("KIMI").model("kimi-test").build()));
		assertTrue(record.getAnalysisMessages().isEmpty());
	}

	@Test
	void unavailableProviderIsRejectedBeforeModelCall() {
		assertThrows(IllegalArgumentException.class, () -> service.chat("task-1", RLAnalysisChatRequest.builder()
				.message("test").provider("OPENAI").model("gpt-test").build()));
		verify(gateway, never()).complete(any(), any(), any(), any(), any(), any());
	}

	private RLTrainingTaskDetailVO detail() {
		return RLTrainingTaskDetailVO.builder()
				.task(RLTrainingTaskVO.builder().taskId("task-1").modelName("dqn-demo").build())
				.metrics(record.getMetrics()).dataSnapshots(List.of()).parameterChanges(List.of())
				.analysisFeedback(record.getAnalysisFeedback()).parentComparisonNotes(List.of())
				.aiAnalysis(record.getAiAnalysis()).analysisHistory(record.getAnalysisHistory())
				.analysisMessages(record.getAnalysisMessages()).build();
	}

	private static RLTokenUsage usage() {
		return RLTokenUsage.builder().promptTokens(500).completionTokens(100).totalTokens(600).build();
	}

	private static RLAnalysisCapabilityVO capability() {
		return RLAnalysisCapabilityVO.builder().defaultProvider("KIMI").providers(List.of(
				RLAnalysisProviderVO.builder().provider("KIMI").displayName("Kimi").configuredModel("kimi-test").build(),
				RLAnalysisProviderVO.builder().provider("DEEPSEEK").displayName("DeepSeek")
						.configuredModel("deepseek-test").build())).build();
	}

	private static String validReport() {
		return """
				```json
				{"summary":"训练有所改善，但样本有限","findings":[{"category":"评估","severity":"INFO",
				"observation":"胜率 55%","interpretation":"仍需更多样本","confidence":"LOW","evidence":["round=2"]}],
				"suggestions":[{"parameter":"lr","currentValue":0.001,"suggestedValue":0.0005,
				"reason":"降低更新波动","expectedMetric":"loss","risk":"收敛变慢","scope":"NEXT_TASK"}],
				"experimentPlan":"保持其他参数不变，重复三个随机种子","limitations":["评估样本不足"]}
				```
				""";
	}
}
