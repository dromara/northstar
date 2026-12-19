package org.dromara.northstar.app.mcp.security;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Set;

import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.support.McpErrorCode;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.core.env.Environment;

import io.modelcontextprotocol.common.McpTransportContext;

class McpAuthorizationServiceTest {

	private Environment environment;
	private McpProperties properties;
	private McpAuthorizationService service;

	@BeforeEach
	void setUp() {
		environment = mock(Environment.class);
		properties = new McpProperties();
		service = new McpAuthorizationService(environment, properties);
	}

	@Test
	void enforcesScopeMatrix() {
		McpSyncRequestContext reader = context(new McpPrincipal("reader", Set.of(McpScope.READ), "req"));
		assertThatCode(() -> service.authorize(reader, McpScope.READ)).doesNotThrowAnyException();
		assertThatThrownBy(() -> service.authorize(reader, McpScope.WRITE))
				.isInstanceOf(McpToolException.class).extracting("code").isEqualTo(McpErrorCode.FORBIDDEN);

		McpSyncRequestContext simulator = context(
				new McpPrincipal("sim", Set.of(McpScope.READ, McpScope.TRADE_SIM), "req"));
		assertThatCode(() -> service.authorize(simulator, McpScope.TRADE_SIM)).doesNotThrowAnyException();
		McpSyncRequestContext simulatorWithoutRead = context(new McpPrincipal("sim", Set.of(McpScope.TRADE_SIM), "req"));
		assertThatThrownBy(() -> service.authorize(simulatorWithoutRead, McpScope.TRADE_SIM))
				.isInstanceOf(McpToolException.class).hasMessageContaining("read");
	}

	@Test
	void liveTradingRequiresGlobalFlagAndLiveScope() {
		properties.setAllowLiveTrading(false);
		McpSyncRequestContext live = context(
				new McpPrincipal("live", Set.of(McpScope.READ, McpScope.TRADE_LIVE), "req"));
		assertThatThrownBy(() -> service.authorize(live, McpScope.TRADE_LIVE))
				.isInstanceOf(McpToolException.class).extracting("code").isEqualTo(McpErrorCode.LIVE_TRADING_DISABLED);
		properties.setAllowLiveTrading(true);
		assertThatCode(() -> service.authorize(live, McpScope.TRADE_LIVE)).doesNotThrowAnyException();
	}

	@Test
	void demoRejectsEveryWrite() {
		when(environment.matchesProfiles("demo")).thenReturn(true);
		McpSyncRequestContext writer = context(new McpPrincipal("writer", Set.of(McpScope.READ, McpScope.WRITE), "req"));
		assertThatCode(() -> service.authorize(writer, McpScope.READ)).doesNotThrowAnyException();
		assertThatThrownBy(() -> service.authorize(writer, McpScope.WRITE))
				.isInstanceOf(McpToolException.class).hasMessageContaining("demo");
	}

	@Test
	void missingPrincipalIsRejected() {
		assertThatThrownBy(() -> service.authorize(null, McpScope.READ))
				.isInstanceOf(McpToolException.class).extracting("code").isEqualTo(McpErrorCode.UNAUTHENTICATED);
	}

	private McpSyncRequestContext context(McpPrincipal principal) {
		McpSyncRequestContext context = mock(McpSyncRequestContext.class);
		when(context.transportContext()).thenReturn(McpTransportContext.create(
				java.util.Map.of(McpAuthorizationService.PRINCIPAL_KEY, principal)));
		return context;
	}
}
