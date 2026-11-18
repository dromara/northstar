package org.dromara.northstar.common.model.review;

import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

/**
 * 持仓简报
 */
public record PositionBrief(
		String contractId,
		String symbol,
		PositionDirectionEnum direction,
		double volume,
		double avgPrice,
		double profit) {

}
