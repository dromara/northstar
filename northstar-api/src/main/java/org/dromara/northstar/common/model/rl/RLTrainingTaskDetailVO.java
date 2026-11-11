package org.dromara.northstar.common.model.rl;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 训练任务详情：任务信息 + 每轮指标。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLTrainingTaskDetailVO {

	private RLTrainingTaskVO task;
	private List<RLRoundMetrics> metrics;
	/** 验证集评估间隔（每 N 轮评估一次，含末轮） */
	private Integer evalInterval;
	private List<RLDataSnapshot> dataSnapshots;
	private List<RLParameterChange> parameterChanges;
	private List<RLAnalysisFeedback> analysisFeedback;
	private RLRoundMetrics parentMetrics;
	private Boolean parentComparable;
	private List<String> parentComparisonNotes;
	private RLRobustnessMetrics robustness;
	private RLAIAnalysisReport aiAnalysis;
	private List<RLAIAnalysisReport> analysisHistory;
	private List<RLAnalysisMessage> analysisMessages;
}
