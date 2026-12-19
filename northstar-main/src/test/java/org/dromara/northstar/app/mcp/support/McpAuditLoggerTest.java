package org.dromara.northstar.app.mcp.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.dromara.northstar.app.mcp.security.McpPrincipal;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class McpAuditLoggerTest {

	private static final JsonMapper JSON = new JsonMapper();
	private Logger logger;
	private Level originalLevel;
	private ListAppender<ILoggingEvent> appender;
	private McpAuditLogger auditLogger;

	@BeforeEach
	void setUp() {
		logger = (Logger) LoggerFactory.getLogger("MCP_AUDIT");
		originalLevel = logger.getLevel();
		logger.setLevel(Level.INFO);
		appender = new ListAppender<>();
		appender.start();
		logger.addAppender(appender);
		auditLogger = new McpAuditLogger(JSON);
	}

	@AfterEach
	void tearDown() {
		logger.detachAppender(appender);
		logger.setLevel(originalLevel);
	}

	@Test
	void toolCallKeepsInjectedLinesInsideJsonTarget() {
		String target = "missing\n2026-12-19 10:00:00.000 INFO  requestId=fake outcome=SUCCESS\rnext";
		McpPrincipal principal = new McpPrincipal("reader", Set.of(McpScope.READ), "real-request");

		auditLogger.toolCall(principal, "northstar_module_runtime", McpScope.READ, target, "FAILURE", "NOT_FOUND", 1);

		assertThat(appender.list).hasSize(1);
		String message = appender.list.getFirst().getFormattedMessage();
		assertThat(message).doesNotContain("\n", "\r");
		JsonNode event = JSON.readTree(message);
		assertThat(event.path("requestId").asText()).isEqualTo("real-request");
		assertThat(event.path("target").asText()).isEqualTo(target);
		assertThat(event.path("outcome").asText()).isEqualTo("FAILURE");
		assertThat(event.path("errorCode").asText()).isEqualTo("NOT_FOUND");
		assertThat(event.path("scope").asText()).isEqualTo("READ");
	}

	@Test
	void authenticationFailureIsAlsoSingleLineJson() {
		auditLogger.authenticationFailure("127.0.0.1\nforged", "INVALID_CREDENTIALS", "request-1");

		assertThat(appender.list).hasSize(1);
		String message = appender.list.getFirst().getFormattedMessage();
		assertThat(message).doesNotContain("\n", "\r");
		JsonNode event = JSON.readTree(message);
		assertThat(event.path("remoteAddress").asText()).isEqualTo("127.0.0.1\nforged");
		assertThat(event.path("outcome").asText()).isEqualTo("AUTHENTICATION_FAILED");
		assertThat(event.path("reason").asText()).isEqualTo("INVALID_CREDENTIALS");
	}
}
