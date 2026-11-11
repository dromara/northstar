package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLAnalysisChatRequest {

	private String message;
	private String provider;
	private String model;
	private Integer round;
	/** 推理强度（reasoning_effort，如 low/medium/high）；空表示不下发，由平台默认行为决定 */
	private String reasoningEffort;
}
