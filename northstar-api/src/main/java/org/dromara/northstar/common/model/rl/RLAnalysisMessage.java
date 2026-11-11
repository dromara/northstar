package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLAnalysisMessage {

	private String messageId;
	private String role;
	private String content;
	private Long createdAt;
	private String analysisId;
	private String provider;
	private String model;
	private Integer basedOnRound;
	private String inputHash;
	/** 该条 AI 回答单次调用消耗的 token；用户消息无此数据 */
	private RLTokenUsage usage;
	/** 深度思考模型的思考过程；用户消息无此数据 */
	private String reasoningContent;
}
