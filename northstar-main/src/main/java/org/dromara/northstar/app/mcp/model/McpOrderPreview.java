package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.common.constant.ChannelType;

public record McpOrderPreview(McpOrderRequest order, ChannelType channelType, String requiredScope,
		String confirmationToken) {
}
