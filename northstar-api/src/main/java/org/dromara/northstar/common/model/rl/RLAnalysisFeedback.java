package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLAnalysisFeedback {

	private String feedbackId;
	private String suggestion;
	private String parameter;
	private Double suggestedValue;
	private String decision;
	private Double actualValue;
	private Integer effectiveRound;
	private String outcome;
	private long createdAt;
	private Long evaluatedAt;
}
