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
public class RLAnalysisModelCatalogVO {

	private String provider;
	private List<String> models;
	private String configuredModel;
	private boolean fallback;
	private String warning;
}
