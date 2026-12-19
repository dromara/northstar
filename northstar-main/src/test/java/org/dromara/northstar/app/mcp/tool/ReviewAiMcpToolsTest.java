package org.dromara.northstar.app.mcp.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dromara.northstar.app.mcp.model.McpAssertCommand;
import org.dromara.northstar.app.mcp.model.McpPage;
import org.dromara.northstar.app.mcp.model.McpReviewNoteCommand;
import org.dromara.northstar.app.mcp.model.McpStrategyDistillCommand;
import org.dromara.northstar.app.mcp.model.McpSummaryDraftCommand;
import org.dromara.northstar.app.mcp.security.McpAuthorizationService;
import org.dromara.northstar.app.mcp.security.McpPrincipal;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpAuditLogger;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.rl.RLAnalysisService;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.review.Verdict;
import org.dromara.northstar.review.ChartContextService;
import org.dromara.northstar.review.ReviewNoteService;
import org.dromara.northstar.review.SmartStrategyService;
import org.dromara.northstar.review.llm.ReviewLlmService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import tools.jackson.databind.json.JsonMapper;

class ReviewAiMcpToolsTest {

	private McpSyncRequestContext context;
	private McpAuthorizationService authorization;
	private McpToolExecutor executor;

	@BeforeEach
	void setUp() {
		context = mock(McpSyncRequestContext.class);
		McpPrincipal principal = new McpPrincipal("agent", Set.of(McpScope.READ, McpScope.WRITE), "request");
		when(context.transportContext()).thenReturn(McpTransportContext.create(
				Map.of(McpAuthorizationService.PRINCIPAL_KEY, principal)));
		authorization = mock(McpAuthorizationService.class);
		when(authorization.principal(context)).thenReturn(principal);
		when(authorization.authorize(eq(context), any(McpScope.class))).thenReturn(principal);
		executor = new McpToolExecutor(authorization, mock(McpAuditLogger.class), new JsonMapper());
	}

	@Test
	void reviewRecordsRequiresReadAndAppliesLimit() {
		ReviewNoteService noteService = mock(ReviewNoteService.class);
		when(noteService.listRecords(any(), any(), any(), any(), any(), any(), any())).thenReturn(List.of());
		ReviewMcpTools tools = new ReviewMcpTools(noteService, mock(ChartContextService.class), mock(ReviewLlmService.class), executor);

		CallToolResult result = tools.records(context, "acc", null, null, null, null, null, null, 10);

		assertThat(result.isError()).isFalse();
		assertThat(result.structuredContent()).isInstanceOf(McpPage.class);
		verify(authorization).authorize(context, McpScope.READ);
	}

	@Test
	void reviewSaveAndSummaryDraftUseWriteScopeAndSynchronousService() {
		ReviewNoteService noteService = mock(ReviewNoteService.class);
		ReviewLlmService llmService = mock(ReviewLlmService.class);
		ReviewMcpTools tools = new ReviewMcpTools(noteService, mock(ChartContextService.class), llmService, executor);
		McpReviewNoteCommand note = new McpReviewNoteCommand("acc", "open", "close", null, null,
				Verdict.POSITIVE, "reason", null, List.of(), List.of());

		tools.saveNote(context, note);
		tools.draftSummary(context, "note", new McpSummaryDraftCommand(Interval.M1, List.of(), "KIMI", null));

		verify(noteService).saveNote(any());
		verify(llmService).draftSummary(eq("note"), any());
		verify(authorization, org.mockito.Mockito.times(2)).authorize(context, McpScope.WRITE);
	}

	@Test
	void strategyDistillUsesSynchronousService() {
		ReviewLlmService llmService = mock(ReviewLlmService.class);
		SmartStrategyMcpTools tools = new SmartStrategyMcpTools(mock(SmartStrategyService.class), llmService,
				mock(RLAnalysisService.class), executor);

		CallToolResult result = tools.distill(context, new McpStrategyDistillCommand("acc", "KIMI", null));

		assertThat(result.isError()).isFalse();
		verify(llmService).distillStrategy(any());
		verify(authorization).authorize(context, McpScope.WRITE);
	}

	@Test
	void entryAnalysisUsesSynchronousServiceWithoutTradingScope() {
		ReviewLlmService llmService = mock(ReviewLlmService.class);
		SmartStrategyMcpTools tools = new SmartStrategyMcpTools(mock(SmartStrategyService.class), llmService,
				mock(RLAnalysisService.class), executor);
		McpAssertCommand request = new McpAssertCommand("acc", null, "rb2505@SHFE@FUTURES@CTP",
				Interval.M1, List.of(), 100, "KIMI", null);

		CallToolResult result = tools.assertEntry(context, request);

		assertThat(result.isError()).isFalse();
		verify(llmService).assertEntry(any());
		verify(authorization).authorize(context, McpScope.WRITE);
		verify(authorization, org.mockito.Mockito.never()).authorize(eq(context), eq(McpScope.TRADE_LIVE));
	}
}
