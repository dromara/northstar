package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 一键将报告中的某条调参建议归纳生成分析反馈记录的请求。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLSuggestionFeedbackRequest {

	/** 目标报告 ID */
	private String analysisId;

	/** 报告 suggestions 数组中的索引 */
	private Integer suggestionIndex;

	/** 外层选中的平台；为空时回退到生成报告所用的平台 */
	private String provider;

	/** 外层选中的模型；为空时回退到生成报告所用的模型 */
	private String model;

	/** 推理强度（reasoning_effort）；空表示不下发 */
	private String reasoningEffort;
}
