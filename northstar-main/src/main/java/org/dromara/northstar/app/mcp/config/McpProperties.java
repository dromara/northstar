package org.dromara.northstar.app.mcp.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

@Data
@ConfigurationProperties(prefix = "northstar.mcp")
public class McpProperties {

	private String clientsJson = "[]";
	private List<String> allowedIps = List.of("127.0.0.1", "::1");
	private List<String> allowedOrigins = List.of();
	private boolean allowLiveTrading;
	private Duration confirmationTtl = Duration.ofSeconds(60);
	private int maxRequestsPerMinute = 120;
	private int maxRequestBodyBytes = 262144;
	private int maxBarsPerResponse = 1000;
	private int maxMarketQueryRangeDays = 92;

	public void validate() {
		if (confirmationTtl == null || confirmationTtl.isNegative() || confirmationTtl.isZero()) {
			throw new IllegalStateException("northstar.mcp.confirmation-ttl 必须大于 0");
		}
		if (maxRequestsPerMinute <= 0 || maxRequestBodyBytes <= 0 || maxBarsPerResponse <= 0
				|| maxMarketQueryRangeDays <= 0) {
			throw new IllegalStateException("MCP 限制配置必须为正数");
		}
		if (allowedIps == null || allowedIps.isEmpty()) {
			throw new IllegalStateException("northstar.mcp.allowed-ips 至少包含一个地址");
		}
	}
}
