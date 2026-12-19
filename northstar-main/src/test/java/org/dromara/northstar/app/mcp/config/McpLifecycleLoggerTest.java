package org.dromara.northstar.app.mcp.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.dromara.northstar.app.mcp.security.McpClientRegistry;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

class McpLifecycleLoggerTest {

	@Test
	void logsEffectiveEndpointAndSecurityPolicyWithoutCredentials() {
		String secret = "0123456789abcdef0123456789abcdef";
		McpProperties properties = new McpProperties();
		properties.setClientsJson(secret);
		properties.setAllowLiveTrading(true);
		properties.setAllowedIps(List.of("127.0.0.1", "::1"));
		properties.setAllowedOrigins(List.of("https://agent.example"));
		McpClientRegistry clientRegistry = mock(McpClientRegistry.class);
		when(clientRegistry.clientCount()).thenReturn(2);
		McpServerStreamableHttpProperties serverProperties = mock(McpServerStreamableHttpProperties.class);
		when(serverProperties.getMcpEndpoint()).thenReturn("/mcp");
		Logger logger = (Logger) LoggerFactory.getLogger(McpLifecycleLogger.class);
		ListAppender<ILoggingEvent> appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		try {
			new McpLifecycleLogger(properties, clientRegistry, serverProperties).onApplicationReady();

			assertThat(appender.list).hasSize(1);
			ILoggingEvent event = appender.list.get(0);
			assertThat(event.getLevel()).isEqualTo(Level.INFO);
			assertThat(event.getFormattedMessage())
					.contains("Northstar MCP 服务已启动", "endpoint=/mcp", "protocol=STREAMABLE", "clientCount=2",
							"liveTrading=true", "allowedIps=[127.0.0.1, ::1]",
							"allowedOrigins=[https://agent.example]")
					.doesNotContain(secret);
		} finally {
			logger.detachAppender(appender);
			appender.stop();
		}
	}
}
