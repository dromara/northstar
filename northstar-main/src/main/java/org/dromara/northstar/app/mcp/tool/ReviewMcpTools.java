package org.dromara.northstar.app.mcp.tool;

import java.util.List;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpPage;
import org.dromara.northstar.app.mcp.model.McpReviewNoteCommand;
import org.dromara.northstar.app.mcp.model.McpSummaryDraftCommand;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpIndicatorSemantics;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.Outcome;
import org.dromara.northstar.common.model.review.ReviewState;
import org.dromara.northstar.common.model.review.SummaryStatus;
import org.dromara.northstar.review.ChartContextService;
import org.dromara.northstar.review.ReviewNoteService;
import org.dromara.northstar.review.llm.ReviewLlmService;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class ReviewMcpTools {

	private final ReviewNoteService noteService;
	private final ChartContextService chartContextService;
	private final ReviewLlmService llmService;
	private final McpToolExecutor executor;

	public ReviewMcpTools(ReviewNoteService noteService, ChartContextService chartContextService,
			ReviewLlmService llmService, McpToolExecutor executor) {
		this.noteService = noteService;
		this.chartContextService = chartContextService;
		this.llmService = llmService;
		this.executor = executor;
	}

	@McpTool(name = "northstar_review_records", description = "查询账户开平仓复盘记录及批注状态，最新记录优先",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult records(McpSyncRequestContext context,
			@McpToolParam(description = "交易账户 ID") String accountId,
			@McpToolParam(required = false, description = "完整合约 ID") String contractId,
			@McpToolParam(required = false, description = "盈亏结果") Outcome outcome,
			@McpToolParam(required = false, description = "复盘状态") ReviewState reviewState,
			@McpToolParam(required = false, description = "标签") String tag,
			@McpToolParam(required = false, description = "平仓时间下限 epoch 毫秒") Long fromTime,
			@McpToolParam(required = false, description = "平仓时间上限 epoch 毫秒") Long toTime,
			@McpToolParam(required = false, description = "返回条数，默认 100，最大 500") Integer limit) {
		return executor.execute(context, "northstar_review_records", McpScope.READ, accountId, () -> {
			McpValidation.requireText(accountId, "accountId");
			if (fromTime != null && toTime != null && toTime < fromTime) {
				throw McpToolException.invalidArgument("toTime 不能早于 fromTime");
			}
			int size = McpValidation.limit(limit, 500, 100);
			return McpPage.of(noteService.listRecords(accountId, contractId, outcome, reviewState, tag, fromTime, toTime), size);
		});
	}

	@McpTool(name = "northstar_review_chart_context", description = "重建指定开平仓记录的 K 线、持仓锚点和指标序列。" + McpIndicatorSemantics.DESCRIPTION,
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = true))
	public CallToolResult chartContext(McpSyncRequestContext context,
			@McpToolParam(description = "交易账户 ID") String accountId,
			@McpToolParam(description = "开仓成交 ID") String openTradeId,
			@McpToolParam(description = "平仓成交 ID") String closeTradeId,
			@McpToolParam(description = "周期别名，如 1m、15m、1h、1d") String interval,
			@McpToolParam(required = false, description = "指标规格") List<IndicatorSpec> indicators,
			@McpToolParam(required = false, description = "前置 K 线根数，最大 600") Integer contextBefore,
			@McpToolParam(required = false, description = "后置 K 线根数，最大 600") Integer contextAfter,
			@McpToolParam(required = false, description = "开仓成交时间戳") Long openTimestamp,
			@McpToolParam(required = false, description = "平仓成交时间戳") Long closeTimestamp) {
		return executor.execute(context, "northstar_review_chart_context", McpScope.READ, openTradeId + "/" + closeTradeId, () -> {
			McpValidation.requireText(accountId, "accountId");
			McpValidation.requireText(openTradeId, "openTradeId");
			McpValidation.requireText(closeTradeId, "closeTradeId");
			McpValidation.requireText(interval, "interval");
			validateIndicators(indicators);
			if (contextBefore != null && (contextBefore < 0 || contextBefore > 600)
					|| contextAfter != null && (contextAfter < 0 || contextAfter > 600)) {
				throw McpToolException.invalidArgument("contextBefore/contextAfter 必须在 0 到 600 之间");
			}
			return chartContextService.chartContext(accountId, openTradeId, closeTradeId, Interval.fromAlias(interval),
					indicators, contextBefore == null ? 0 : contextBefore, contextAfter == null ? 0 : contextAfter,
					openTimestamp, closeTimestamp);
		});
	}

	@McpTool(name = "northstar_review_note_get", description = "查询指定复盘批注",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult getNote(McpSyncRequestContext context, @McpToolParam(description = "批注 ID") String id) {
		return executor.execute(context, "northstar_review_note_get", McpScope.READ, id,
				() -> noteService.getNote(McpValidation.requireText(id, "id")));
	}

	@McpTool(name = "northstar_review_note_save", description = "保存或更新开平仓记录的人工复盘批注",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult saveNote(McpSyncRequestContext context,
			@McpToolParam(description = "复盘批注") McpReviewNoteCommand note) {
		return executor.execute(context, "northstar_review_note_save", McpScope.WRITE,
				note == null ? "unknown" : note.openTradeId() + "/" + note.closeTradeId(), () -> {
					if (note == null) {
						throw McpToolException.invalidArgument("note 不能为空");
					}
					return noteService.saveNote(note.toRequest());
				});
	}

	@McpTool(name = "northstar_review_summary_draft", description = "调用大模型根据图表、指标和人工理由起草复盘总结并置为草稿",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult draftSummary(McpSyncRequestContext context,
			@McpToolParam(description = "批注 ID") String id,
			@McpToolParam(description = "总结起草参数") McpSummaryDraftCommand request) {
		return executor.execute(context, "northstar_review_summary_draft", McpScope.WRITE, id, () -> {
			McpValidation.requireText(id, "id");
			if (request == null) {
				throw McpToolException.invalidArgument("request 不能为空");
			}
			return llmService.draftSummary(id, request.toRequest());
		});
	}

	@McpTool(name = "northstar_review_summary_confirm", description = "确认复盘总结，可附带用户修改稿",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult confirmSummary(McpSyncRequestContext context,
			@McpToolParam(description = "批注 ID") String id,
			@McpToolParam(description = "最终总结内容") String summary) {
		return executor.execute(context, "northstar_review_summary_confirm", McpScope.WRITE, id, () -> {
			McpValidation.requireText(id, "id");
			McpValidation.requireText(summary, "summary");
			if (summary.length() > 4000) {
				throw McpToolException.invalidArgument("总结内容不能超过 4000 字符");
			}
			return noteService.updateSummary(id, summary, SummaryStatus.CONFIRMED);
		});
	}

	private void validateIndicators(List<IndicatorSpec> indicators) {
		if (indicators == null) {
			return;
		}
		if (indicators.size() > 20) {
			throw McpToolException.invalidArgument("指标数量不能超过 20 个");
		}
		indicators.forEach(spec -> {
			if (spec == null) {
				throw McpToolException.invalidArgument("指标规格不能为空");
			}
			McpValidation.requireText(spec.type(), "indicators.type");
		});
	}
}
