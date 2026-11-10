package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLFeatureMetrics {

	private String feature;
	private long samples;
	private long invalidValues;
	private Double mean;
	private Double stdDev;
	private Double min;
	private Double max;
}
