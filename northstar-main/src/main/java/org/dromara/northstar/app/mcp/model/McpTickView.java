package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.model.core.Tick;

public record McpTickView(String contractId, String name, String symbol, ChannelType channel, double lastPrice,
		double priceChange, double volume, long openInterest, int openInterestDelta, int precision, long timestamp) {

	public static McpTickView from(Tick tick) {
		return new McpTickView(tick.contract().contractId(), tick.contract().name(), tick.contract().symbol(),
				tick.channelType(), tick.lastPrice(), tick.lastPrice() - tick.preSettlePrice(), tick.volume(),
				tick.openInterest(), tick.openInterestDelta(), tick.contract().pricePrecision(), tick.actionTimestamp());
	}
}
