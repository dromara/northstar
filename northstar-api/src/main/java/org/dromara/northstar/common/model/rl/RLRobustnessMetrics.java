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
public class RLRobustnessMetrics {

	private int sampleSize;
	private List<String> taskIds;
	private Double returnMean;
	private Double returnStdDev;
	private Double returnMin;
	private Double returnMax;
	private Double maxDrawdownMean;
	private int independentTestCount;
	private String note;
}
