package org.dromara.northstar.common.model.rl;

import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 每轮训练指标。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLRoundMetrics {

	private Integer round;
	/** 平均奖励（每条 transition） */
	private Double avgReward;
	/** 本轮累计回报 */
	private Double cumulativeReward;
	/** 训练 loss（Python stdout 结构化输出） */
	private Double loss;
	private Double epsilon;
	private Double lr;
	/** 平均决策间隔（bar 数/决策，观测触发条件松紧） */
	private Double avgDecisionInterval;
	/** 验证集胜率（每 N 轮评估一次） */
	private Double evalWinRate;
	/** 验证集盈亏比（null = 未评估，或全胜/零交易时无亏损不可比） */
	private Double evalProfitFactor;
	/** 验证集交易笔数 */
	private Integer evalTrades;
	/** 验证集收益率（%） */
	private Double evalReturn;
	/** 验证集实际利润（期末权益 - 初始权益） */
	private Double evalProfit;
	/** 验证集实际手续费（平仓记录合计） */
	private Double evalFee;
	private String evalStatus;
	private Double evalMaxDrawdown;
	private String evalDrawdownStart;
	private String evalDrawdownEnd;
	private Double evalAvgWin;
	private Double evalAvgLoss;
	private Double evalGrossProfit;
	private Double evalGrossLoss;
	private Double evalTurnover;
	private Double evalExposure;
	private Double evalAvgHoldingBars;
	private Integer evalMaxConsecutiveLosses;

	private Integer newTransitions;
	private Integer newSamples;
	private Integer requestedGradSteps;
	private Integer trainedSteps;
	private Integer bufferSize;
	private Double effectiveGamma;
	private Integer episodeCount;
	private Integer zeroSampleEpisodes;
	private Integer warmupIncompleteEpisodes;
	private Integer terminatedEpisodes;
	private Integer truncatedEpisodes;
	private Integer formalBars;
	private Integer trainingTrades;
	private Integer zeroTradeEpisodes;
	private Double avgEpisodeReward;
	private Double avgRewardPerBar;
	private Double avgEpisodeReturn;
	private Double rewardStdDev;
	private Double rewardMin;
	private Double rewardMax;
	private Map<String, Integer> actionCounts;
	private Map<String, Integer> explorationActionCounts;
	private Map<String, Integer> exploitationActionCounts;
	private List<RLFeatureMetrics> featureMetrics;

	private Double lossStdDev;
	private Double lossMax;
	private Double qMean;
	private Double targetQMean;
	private Double tdErrorMean;
	private Double gradNormMean;
	private Double gradClippedRatio;
	private Long trainingDurationMs;
	private Long evaluationDurationMs;
	private Map<String, Integer> bufferActionCounts;
	private Map<String, Integer> bufferContractCounts;
	private Double bufferTerminatedRatio;

	private List<RLContractMetrics> contractMetrics;
	private RLEvaluationMetrics testEvaluation;
	private Map<String, Double> effectiveHyperParams;
}
