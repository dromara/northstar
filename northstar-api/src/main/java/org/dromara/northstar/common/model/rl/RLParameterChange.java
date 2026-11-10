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
public class RLParameterChange {

	private int effectiveRound;
	private long changedAt;
	private String source;
	private Map<String, Double> oldValues;
	private Map<String, Double> newValues;
}
