package org.dromara.northstar.app.mcp.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.dromara.northstar.app.mcp.config.McpProperties;
import org.junit.jupiter.api.Test;

class McpClientRegistryTest {

	private static final String TOKEN = "0123456789abcdef0123456789abcdef";
	private static final String TOKEN2 = "abcdef0123456789abcdef0123456789";

	@Test
	void authenticatesRegisteredClientAndClearsRawConfiguration() {
		McpProperties properties = properties("[{\"clientId\":\"agent\",\"token\":\"" + TOKEN
				+ "\",\"scopes\":[\"read\",\"write\"]},{\"clientId\":\"reader\",\"token\":\"" + TOKEN2
				+ "\",\"scopes\":[\"read\"]}]");
		McpClientRegistry registry = new McpClientRegistry(properties);

		McpPrincipal principal = registry.authenticate("Bearer " + TOKEN).orElseThrow();
		assertThat(principal.clientId()).isEqualTo("agent");
		assertThat(principal.scopes()).containsExactlyInAnyOrder(McpScope.READ, McpScope.WRITE);
		assertThat(registry.clientCount()).isEqualTo(2);
		assertThat(registry.authenticate("bearer " + TOKEN2)).isPresent();
		assertThat(registry.authenticate("Bearer invalid")).isEmpty();
		assertThat(registry.authenticate(null)).isEmpty();
		assertThat(properties.getClientsJson()).isEqualTo("[]");
	}

	@Test
	void rejectsInvalidClientDefinitions() {
		assertThatThrownBy(() -> new McpClientRegistry(properties("[]"))).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> new McpClientRegistry(properties(
				"[{\"clientId\":\"agent\",\"token\":\"short\",\"scopes\":[\"read\"]}]")))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("32");
		assertThatThrownBy(() -> new McpClientRegistry(properties(
				"[{\"clientId\":\"agent\",\"token\":\"" + TOKEN + "\",\"scopes\":[\"admin\"]}]")))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("scope");
		String duplicate = "[{\"clientId\":\"agent\",\"token\":\"" + TOKEN
				+ "\",\"scopes\":[\"read\"]},{\"clientId\":\"agent\",\"token\":\"" + TOKEN2
				+ "\",\"scopes\":[\"read\"]}]";
		assertThatThrownBy(() -> new McpClientRegistry(properties(duplicate)))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("重复");
		String duplicateToken = "[{\"clientId\":\"agent1\",\"token\":\"" + TOKEN
				+ "\",\"scopes\":[\"read\"]},{\"clientId\":\"agent2\",\"token\":\"" + TOKEN
				+ "\",\"scopes\":[\"read\"]}]";
		assertThatThrownBy(() -> new McpClientRegistry(properties(duplicateToken)))
				.isInstanceOf(IllegalStateException.class).hasMessageContaining("token");
	}

	private McpProperties properties(String json) {
		McpProperties properties = new McpProperties();
		properties.setClientsJson(json);
		return properties;
	}
}
