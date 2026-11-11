package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLParameterSuggestion {

	private String parameter;
	private Double currentValue;
	private Double suggestedValue;
	private String reason;
	private String expectedMetric;
	private String risk;
	private String scope;
}
