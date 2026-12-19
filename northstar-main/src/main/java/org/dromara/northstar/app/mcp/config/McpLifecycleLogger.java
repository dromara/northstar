package org.dromara.northstar.app.mcp.config;

import org.dromara.northstar.app.mcp.security.McpClientRegistry;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@McpComponent
public class McpLifecycleLogger {

	private final McpProperties properties;
	private final McpClientRegistry clientRegistry;
	private final McpServerStreamableHttpProperties serverProperties;

	public McpLifecycleLogger(McpProperties properties, McpClientRegistry clientRegistry,
			McpServerStreamableHttpProperties serverProperties) {
		this.properties = properties;
		this.clientRegistry = clientRegistry;
		this.serverProperties = serverProperties;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void onApplicationReady() {
		log.info("Northstar MCP 服务已启动: endpoint={}, protocol=STREAMABLE, clientCount={}, liveTrading={}, allowedIps={}, allowedOrigins={}",
				serverProperties.getMcpEndpoint(), clientRegistry.clientCount(), properties.isAllowLiveTrading(),
				properties.getAllowedIps(), properties.getAllowedOrigins());
	}
}
