package org.dromara.northstar.app.mcp.model;

import java.util.List;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.ConnectionState;
import org.dromara.northstar.common.constant.GatewayUsage;
import org.dromara.northstar.common.model.ContractSimpleInfo;
import org.dromara.northstar.common.model.GatewayDescription;
import org.dromara.northstar.common.model.GatewayVO;

public record McpGatewayView(String gatewayId, String description, ChannelType channelType, GatewayUsage gatewayUsage,
		boolean autoConnect, List<ContractSimpleInfo> subscribedContracts, String bindedMktGatewayId, boolean active,
		ConnectionState connection) {

	public static McpGatewayView from(GatewayVO value) {
		GatewayDescription description = value.getDescription();
		return new McpGatewayView(description.getGatewayId(), description.getDescription(), description.getChannelType(),
				description.getGatewayUsage(), description.isAutoConnect(), description.getSubscribedContracts(),
				description.getBindedMktGatewayId(), value.isActive(), value.getConnection());
	}
}
