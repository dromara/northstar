package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.common.model.review.ReviewNoteDTO;
import org.dromara.northstar.common.model.review.ReviewPerspective;
import org.dromara.northstar.common.model.review.Verdict;

public record McpReviewNoteCommand(String accountId, String openTradeId, String closeTradeId, Long openTimestamp,
		Long closeTimestamp, Verdict verdict, String openReason, String closeReason, List<String> tags,
		List<ReviewPerspective> perspectives) {

	public ReviewNoteDTO toRequest() {
		McpValidation.requireText(accountId, "accountId");
		McpValidation.requireText(openTradeId, "openTradeId");
		McpValidation.requireText(closeTradeId, "closeTradeId");
		if (openReason != null && openReason.length() > 10_000 || closeReason != null && closeReason.length() > 10_000) {
			throw McpToolException.invalidArgument("开平仓理由不能超过 10000 字符");
		}
		if (tags != null && tags.size() > 50 || perspectives != null && perspectives.size() > 20) {
			throw McpToolException.invalidArgument("标签或周期视角数量超过限制");
		}
		if (tags != null) {
			tags.forEach(tag -> {
				String value = McpValidation.requireText(tag, "tags");
				if (value.length() > 100) {
					throw McpToolException.invalidArgument("单个标签不能超过 100 字符");
				}
			});
		}
		if (perspectives != null) {
			perspectives.forEach(perspective -> {
				if (perspective == null || perspective.comment() != null && perspective.comment().length() > 5_000) {
					throw McpToolException.invalidArgument("周期视角不能为空且观察内容不能超过 5000 字符");
				}
			});
		}
		return new ReviewNoteDTO(accountId, openTradeId, closeTradeId, openTimestamp, closeTimestamp, verdict,
				openReason, closeReason, tags, perspectives);
	}
}
