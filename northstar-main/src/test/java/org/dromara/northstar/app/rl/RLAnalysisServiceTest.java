package org.dromara.northstar.app.rl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.dromara.northstar.common.model.rl.RLAIAnalysisReport;
import org.dromara.northstar.common.model.rl.RLAnalysisCapabilityVO;
import org.dromara.northstar.common.model.rl.RLAnalysisChatRequest;
import org.dromara.northstar.common.model.rl.RLAnalysisMessage;
import org.dromara.northstar.common.model.rl.RLAnalysisProviderVO;
import org.dromara.northstar.common.model.rl.RLAnalysisRequest;
import org.dromara.northstar.common.model.rl.RLRoundMetrics;
import org.dromara.northstar.common.model.rl.RLTokenUsage;
import org.dromara.northstar.common.model.rl.RLTrainingTaskDetailVO;
import org.dromara.northstar.common.model.rl.RLTrainingTaskVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
				.analysisHistory(new ArrayList<>()).analysisMessages(new ArrayList<>()).build();
		when(gateway.capability()).thenReturn(capability());
		when(trainingService.detail("task-1")).thenAnswer(_ -> detail());
		doAnswer(invocation -> {
			Consumer<RLTrainingTaskRecord> updater = invocation.getArgument(1);
			updater.accept(record);
			return null;
		}).when(trainingService).updateAnalysisState(eq("task-1"), any());
	}

	@Test
	void generateUsesLatestEvaluationAndPersistsImmutableReport() {
		when(gateway.complete(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion(validReport(), usage(), "推理：样本有限，置信度需降低"));

		RLAIAnalysisReport report = service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").build());

		assertEquals(2, report.getBasedOnRound(), "默认选择最后一次有效评估而非最后采样轮");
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
	void generatePassesReasoningEffortAndReportTimeout() {
		when(gateway.complete(eq("KIMI"), eq("kimi-test"), anyString(), anyString(), any(), any()))
				.thenReturn(new RLAnalysisGateway.Completion(validReport(), usage(), null));
		ArgumentCaptor<Duration> timeout = ArgumentCaptor.forClass(Duration.class);
		ArgumentCaptor<String> effort = ArgumentCaptor.forClass(String.class);

		service.generate("task-1", RLAnalysisRequest.builder()
				.provider("KIMI").model("kimi-test").reasoningEffort("HIGH").build());

		verify(gateway).complete(any(), any(), anyString(), anyString(), timeout.capture(), effort.capture());
		assertEquals(300, timeout.getValue().getSeconds(), "报告生成使用 300 秒读超时");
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
				.analysisFeedback(List.of()).parentComparisonNotes(List.of())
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
