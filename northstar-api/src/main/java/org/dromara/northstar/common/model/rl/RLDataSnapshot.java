package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLDataSnapshot {

	private String contract;
	private String interval;
	private String source;
	private String firstDay;
	private String lastDay;
	private long barCount;
	private long duplicateTimestamps;
	private long invalidBars;
	private String contentHash;
}
