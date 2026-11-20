package org.dromara.northstar.common.model;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.indicator.constant.IndicatorType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Builder
@AllArgsConstructor
@NoArgsConstructor
@Data
public class IndicatorMetadata {

	private String name;
	
	private LineStyle style;
	
	private String group;
	
	private IndicatorPlacement placement;
	
	@Builder.Default
	private IndicatorType type = IndicatorType.CONTINUOUS;
	
	/**
	 * 指标规格类型（如 MA/MACD/BOLL），仅服务端重算场景回填，用于形态标签等按类型分派的逻辑
	 */
	private String specType;
	
}
