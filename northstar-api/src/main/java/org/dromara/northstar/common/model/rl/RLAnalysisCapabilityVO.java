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
public class RLAnalysisCapabilityVO {

	private String defaultProvider;
	private List<RLAnalysisProviderVO> providers;
}
