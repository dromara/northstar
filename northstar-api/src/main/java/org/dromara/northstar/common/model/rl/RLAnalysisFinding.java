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
public class RLAnalysisFinding {

	private String category;
	private String severity;
	private String observation;
	private String interpretation;
	private String confidence;
	private List<String> evidence;
}
