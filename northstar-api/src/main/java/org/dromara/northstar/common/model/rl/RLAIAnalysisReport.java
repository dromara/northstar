package org.dromara.northstar.common.model.rl;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLAIAnalysisReport {

	private String analysisId;
	private Integer basedOnRound;
	private String inputHash;
	private String status;
	private String summary;
	private List<RLAnalysisFinding> findings;
	private List<RLParameterSuggestion> suggestions;
	private String experimentPlan;
	private List<String> limitations;
	private String provider;
	private String model;
	private Long generatedAt;
	private Boolean stale;
	/** 生成该报告单次调用消耗的 token */
	private RLTokenUsage usage;
	/** 深度思考模型的思考过程（平台返回 reasoning_content 时非空，超长已截断） */
	private String reasoningContent;
}
