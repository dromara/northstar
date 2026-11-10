package org.dromara.northstar.common.model.rl;

import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLContractMetrics {

	private String contract;
	private Integer transitions;
	private Integer episodes;
	private Integer zeroSampleEpisodes;
	private Integer warmupIncompleteEpisodes;
	private Integer terminatedEpisodes;
	private Integer truncatedEpisodes;
	private Integer formalBars;
	private Integer trainingTrades;
	private Integer zeroTradeEpisodes;
	private Double cumulativeReward;
	private Double avgEpisodeReward;
	private Double avgRewardPerBar;
	private Double avgEpisodeReturn;
	private Map<String, Integer> actionCounts;
	private Map<String, Integer> explorationActionCounts;
	private Map<String, Integer> exploitationActionCounts;
	private RLEvaluationMetrics evaluation;
}
