package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLEvaluationMetrics {

	private String status;
	private Integer trades;
	private Double winRate;
	private Double profitFactor;
	private Double returnPct;
	private Double profit;
	private Double fee;
	private Double maxDrawdownPct;
	private String drawdownStart;
	private String drawdownEnd;
	private Double avgWin;
	private Double avgLoss;
	private Double grossProfit;
	private Double grossLoss;
	private Double turnover;
	private Double exposurePct;
	private Double avgHoldingBars;
	private Integer maxConsecutiveLosses;
}
