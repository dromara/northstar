package org.dromara.northstar.app.mcp.tool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.model.McpChartView;
import org.dromara.northstar.app.mcp.security.McpAuthorizationService;
import org.dromara.northstar.app.mcp.security.McpPrincipal;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpAuditLogger;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.service.ChartDataService;
import org.dromara.northstar.app.service.IndicatorTypeService;
import org.dromara.northstar.app.service.MarketDataService;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.dromara.northstar.review.IndicatorSeriesCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;
import org.springframework.test.util.ReflectionTestUtils;

import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class MarketMcpToolsTest {

	private static final String CONTRACT_ID = "rb2505@SHFE@FUTURES@CTP";
	private static final long BASE = 1_700_000_000_000L;
	private MarketMcpTools tools;
	private McpSyncRequestContext context;

	@BeforeEach
	void setUp() {
		Contract contract = Contract.builder().contractId(CONTRACT_ID).channelType(ChannelType.CTP).build();
		IContract iContract = mock(IContract.class);
		when(iContract.contract()).thenReturn(contract);
		MarketCenter marketCenter = mock(MarketCenter.class);
		when(marketCenter.getContract(Identifier.of(CONTRACT_ID))).thenReturn(iContract);
		MarketDataService marketDataService = mock(MarketDataService.class);
		when(marketDataService.getRangeBars(eq(CONTRACT_ID), eq(Interval.M1), anyLong(), anyLong()))
				.thenAnswer(invocation -> bars(contract));
		ChartDataService chartDataService = new ChartDataService();
		ReflectionTestUtils.setField(chartDataService, "marketDataService", marketDataService);
		ReflectionTestUtils.setField(chartDataService, "marketCenter", marketCenter);
		ReflectionTestUtils.setField(chartDataService, "indicatorCalculator", new IndicatorSeriesCalculator());

		McpProperties properties = new McpProperties();
		McpPrincipal principal = new McpPrincipal("reader", Set.of(McpScope.READ), "request");
		McpAuthorizationService authorization = mock(McpAuthorizationService.class);
		McpToolExecutor executor = new McpToolExecutor(authorization, mock(McpAuditLogger.class), new JsonMapper());
		tools = new MarketMcpTools(marketDataService, chartDataService, marketCenter, new IndicatorTypeService(), executor, properties);
		context = mock(McpSyncRequestContext.class);
		when(context.transportContext()).thenReturn(McpTransportContext.create(
				Map.of(McpAuthorizationService.PRINCIPAL_KEY, principal)));
		when(authorization.principal(context)).thenReturn(principal);
		when(authorization.authorize(context, McpScope.READ)).thenReturn(principal);
	}

	@Test
	void chartReturnsBarsAndCalculatedIndicators() {
		CallToolResult result = tools.chart(context, CONTRACT_ID, "1m", BASE + 60_000, BASE + 240_000,
				List.of(new IndicatorSpec("EMA", Map.of("period", 2))), 100);

		assertThat(result.isError()).isFalse();
		McpChartView chart = (McpChartView) result.structuredContent();
		assertThat(chart.bars()).hasSize(3);
		assertThat(chart.indicators()).hasSize(1);
		assertThat(chart.indicators().getFirst().data())
				.extracting(value -> value.getTimestamp())
				.containsExactly(BASE + 120_000, BASE + 180_000, BASE + 240_000);
		assertThat(chart.indicators().getFirst().metadata().getName()).isEqualTo("EMA2");
	}

	@Test
	void chartReturnsNoIndicatorsWhenVisibleWindowHasNoBars() {
		CallToolResult result = tools.chart(context, CONTRACT_ID, "1m", BASE + 300_000, BASE + 360_000,
				List.of(new IndicatorSpec("EMA", Map.of("period", 2))), 100);

		assertThat(result.isError()).isFalse();
		McpChartView chart = (McpChartView) result.structuredContent();
		assertThat(chart.bars()).isEmpty();
		assertThat(chart.indicators()).isEmpty();
		assertThat(chart.total()).isZero();
		assertThat(chart.truncated()).isFalse();
	}

	@Test
	void chartRejectsInvalidEmaPeriods() {
		for (Object period : List.of(0, -1, "not-a-number")) {
			CallToolResult result = tools.chart(context, CONTRACT_ID, "1m", 1728348600000L, 1728351900000L,
					List.of(new IndicatorSpec("EMA", Map.of("period", period))), 100);

			assertInvalidArgument(result, "period");
		}
	}

	@Test
	void chartRejectsUnsupportedIndicatorType() {
		CallToolResult result = tools.chart(context, CONTRACT_ID, "1m", 1728348600000L, 1728351900000L,
				List.of(new IndicatorSpec("ATR", Map.of("period", 14))), 100);

		assertInvalidArgument(result, "ATR");
		JsonNode error = new JsonMapper().valueToTree(result.structuredContent());
		assertThat(error.path("message").asText()).contains("northstar_indicator_types");
	}

	private void assertInvalidArgument(CallToolResult result, String expectedMessagePart) {
		assertThat(result.isError()).isTrue();
		JsonNode error = new JsonMapper().valueToTree(result.structuredContent());
		assertThat(error.path("code").asText()).isEqualTo("INVALID_ARGUMENT");
		assertThat(error.path("message").asText()).contains(expectedMessagePart);
	}

	private List<Bar> bars(Contract contract) {
		return java.util.stream.IntStream.range(0, 5)
				.mapToObj(i -> Bar.builder()
						.contract(contract)
						.actionTimestamp(BASE + i * 60_000)
						.actionDay(LocalDate.of(2023, 11, 14))
						.actionTime(LocalTime.of(9, 0).plusMinutes(i))
						.tradingDay(LocalDate.of(2023, 11, 14))
						.openPrice(100 + i)
						.highPrice(101 + i)
						.lowPrice(99 + i)
						.closePrice(100.5 + i)
						.volumeDelta(10)
						.build())
				.toList();
	}
}
