package org.dromara.northstar.app.mcp.config;

import java.util.Map;

import org.dromara.northstar.app.mcp.security.McpAuthenticationFilter;
import org.dromara.northstar.app.mcp.security.McpAuthorizationService;
import org.dromara.northstar.app.mcp.security.McpPrincipal;
import org.springframework.ai.mcp.server.common.autoconfigure.properties.McpServerStreamableHttpProperties;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStreamableServerTransportProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import tools.jackson.databind.json.JsonMapper;

@Configuration
@EnableConfigurationProperties(McpProperties.class)
@ConditionalOnProperty(prefix = "spring.ai.mcp.server", name = "enabled", havingValue = "true")
public class McpConfig {

	public McpConfig(McpProperties properties) {
		properties.validate();
	}

	@Bean
	FilterRegistrationBean<McpAuthenticationFilter> mcpAuthenticationFilterRegistration(McpAuthenticationFilter filter) {
		FilterRegistrationBean<McpAuthenticationFilter> registration = new FilterRegistrationBean<>();
		registration.setFilter(filter);
		registration.addUrlPatterns("/mcp", "/mcp/*");
		registration.setOrder(2);
		return registration;
	}

	@Bean
	WebMvcStreamableServerTransportProvider webMvcStreamableServerTransportProvider(
			@Qualifier("mcpServerJsonMapper") JsonMapper jsonMapper,
			McpServerStreamableHttpProperties serverProperties, McpProperties properties) {
		return WebMvcStreamableServerTransportProvider.builder()
				.jsonMapper(new JacksonMcpJsonMapper(jsonMapper))
				.mcpEndpoint(serverProperties.getMcpEndpoint())
				.keepAliveInterval(serverProperties.getKeepAliveInterval())
				.disallowDelete(serverProperties.isDisallowDelete())
				.maxSessions(serverProperties.getMaxSessions())
				.sessionIdleTimeout(serverProperties.getSessionIdleTimeout())
				.maxRequestSize(properties.getMaxRequestBodyBytes())
				.contextExtractor(request -> {
					Object principal = request.servletRequest()
							.getAttribute(McpAuthenticationFilter.PRINCIPAL_ATTRIBUTE);
					if (principal instanceof McpPrincipal mcpPrincipal) {
						return McpTransportContext.create(Map.of(McpAuthorizationService.PRINCIPAL_KEY, mcpPrincipal));
					}
					return McpTransportContext.EMPTY;
				})
				.build();
	}
}
