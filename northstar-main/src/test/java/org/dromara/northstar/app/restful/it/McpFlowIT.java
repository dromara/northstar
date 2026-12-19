package org.dromara.northstar.app.restful.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.ClosingPolicy;
import org.dromara.northstar.common.constant.ModuleType;
import org.dromara.northstar.common.constant.ModuleUsage;
import org.dromara.northstar.common.constant.TickType;
import org.dromara.northstar.common.event.NorthstarEventType;
import org.dromara.northstar.common.model.ContractSimpleInfo;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.ModuleDescription;
import org.dromara.northstar.common.model.StrategyMetaInfo;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.core.Tick;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

@TestPropertySource(properties = {
		"spring.ai.mcp.server.enabled=true",
		"northstar.mcp.clients-json=" + McpFlowIT.CLIENTS_JSON,
		"northstar.mcp.max-requests-per-minute=1000",
		"northstar.mcp.allow-live-trading=false"
})
class McpFlowIT extends RestE2ESupport {

	static final String CLIENTS_JSON = "[{\"clientId\":\"sim-agent\",\"token\":\"0123456789abcdef0123456789abcdef\",\"scopes\":[\"read\",\"write\",\"trade:sim\",\"trade:live\"]},{\"clientId\":\"reader\",\"token\":\"abcdef0123456789abcdef0123456789\",\"scopes\":[\"read\"]}]";
	private static final String SIM_TOKEN = "0123456789abcdef0123456789abcdef";
	private static final String READER_TOKEN = "abcdef0123456789abcdef0123456789";
	private static final String MKT_GW_ID = "mcpTradeMkt";
	private static final String ACC_GW_ID = "mcpTradeAcc";
	private static final String CONTRACT_ID = "sim9902@SHFE@FUTURES@SIM";
	private static final double BASE_PRICE = 5000;

	private McpTestClient client;
	private Contract contract;

	@BeforeEach
	void setUp() throws Exception {
		reset();
		client = new McpTestClient(mvc, SIM_TOKEN).initialize();
		contract = mktCenter.getContract(Identifier.of(CONTRACT_ID)).contract();
	}

	@Test
	void protocolDiscoveryAuthenticationAndAuthorization() throws Exception {
		JsonNode tools = client.tools();
		assertThat(tools).hasSize(50);
		assertThat(tools.toString())
				.contains("northstar_trade_submit_order", "northstar_market_chart", "northstar_indicator_types",
						"northstar_review_records", "northstar_review_summary_draft", "northstar_ai_strategy_distill",
						"northstar_ai_assert_entry", "readOnlyHint", "destructiveHint")
				.doesNotContain("northstar_gateway_create", "northstar_gateway_update", "northstar_gateway_remove");
		JsonNode orderSubmit = null;
		JsonNode accountGet = null;
		JsonNode marketChart = null;
		JsonNode reviewChart = null;
		JsonNode entryAssert = null;
		for (JsonNode tool : tools) {
			switch (tool.path("name").asText()) {
				case "northstar_trade_submit_order" -> orderSubmit = tool;
				case "northstar_account_get" -> accountGet = tool;
				case "northstar_market_chart" -> marketChart = tool;
				case "northstar_review_chart_context" -> reviewChart = tool;
				case "northstar_ai_assert_entry" -> entryAssert = tool;
				default -> {
				}
			}
		}
		assertThat(orderSubmit.path("inputSchema").path("properties").path("order").path("required").toString())
				.doesNotContain("takeProfit", "stopLoss");
		assertThat(accountGet.path("annotations").path("readOnlyHint").asBoolean()).isTrue();
		assertThat(accountGet.path("annotations").path("destructiveHint").asBoolean()).isFalse();
		for (JsonNode chartTool : List.of(marketChart, reviewChart, entryAssert)) {
			assertThat(chartTool.path("description").asText())
					.contains("specType", "group", "同一根 K 线", "MACD 柱", "unsettled=true");
		}
		assertThat(marketChart.path("inputSchema").path("properties").path("indicators").path("description").asText())
				.contains("完整指标规格列表", "空列表不返回指标");
		assertThat(client.callSuccess("northstar_indicator_types", Map.of()).toString()).contains("MA", "MACD");

		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
				.content("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":{}}"))
				.andExpect(status().isUnauthorized());

		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + SIM_TOKEN)
				.header(HttpHeaders.ORIGIN, "https://malicious.example")
				.content("{}"))
				.andExpect(status().isForbidden());

		mvc.perform(post("/mcp").contentType(MediaType.APPLICATION_JSON)
				.accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + SIM_TOKEN)
				.content(new byte[262145]))
				.andExpect(status().is(413));

		McpTestClient reader = new McpTestClient(mvc, READER_TOKEN).initialize();
		JsonNode denied = reader.callTool("northstar_gateway_disconnect", Map.of("gatewayId", "any"));
		assertThat(denied.path("isError").asBoolean()).isTrue();
		assertThat(denied.path("structuredContent").path("code").asText()).isEqualTo("FORBIDDEN");
	}

	@Test
	void unknownMarketContractReturnsInvalidArgument() throws Exception {
		String unknownContract = "NOPE@SHFE@FUTURES@PLAYBACK";
		for (String tool : List.of("northstar_market_range_bars", "northstar_market_chart")) {
			Map<String, Object> arguments = new java.util.LinkedHashMap<>();
			arguments.put("contractId", unknownContract);
			arguments.put("interval", "1m");
			arguments.put("fromTime", 1728348600000L);
			arguments.put("toTime", 1728351900000L);
			if (tool.equals("northstar_market_range_bars")) {
				arguments.put("limit", 5);
			} else {
				arguments.put("indicators", List.of(Map.of("type", "EMA", "params", Map.of("period", 20))));
			}

			JsonNode result = client.callTool(tool, arguments);

			assertThat(result.path("isError").asBoolean()).as(result.toString()).isTrue();
			assertThat(result.path("structuredContent").path("code").asText()).isEqualTo("INVALID_ARGUMENT");
			assertThat(result.path("structuredContent").path("message").asText()).contains(unknownContract);
		}
	}

	@Test
	void simOrderLifecycleUsesRealMcpCallsAndDeduplicates() throws Exception {
		createSimGateways();
		client.callSuccess("northstar_sim_money_io", Map.of("gatewayId", ACC_GW_ID, "amount", 1000000));
		client.callSuccess("northstar_gateway_connect", Map.of("gatewayId", ACC_GW_ID));
		awaitCondition(() -> accMgr.get(Identifier.of(ACC_GW_ID)).accountBalance() > 0, "等待模拟账户就绪");
		awaitWithTicks(BASE_PRICE, () -> mktCenter.lastTick(contract).isPresent(), "等待行情就绪");

		Map<String, Object> openOrder = order("mcp-open-" + UUID.randomUUID(), "BK");
		JsonNode preview = client.callSuccess("northstar_trade_prepare_order", Map.of("order", openOrder));
		String confirmation = preview.path("confirmationToken").asText();
		JsonNode accepted = client.callSuccess("northstar_trade_submit_order",
				Map.of("order", openOrder, "confirmationToken", confirmation));
		assertThat(accepted.path("status").asText()).isEqualTo("ACCEPTED");
		awaitWithTicks(BASE_PRICE, () -> longPosition() == 1, "等待多头持仓");

		JsonNode duplicate = client.callSuccess("northstar_trade_submit_order",
				Map.of("order", openOrder, "confirmationToken", confirmation));
		assertThat(duplicate.path("originOrderId").asText()).isEqualTo(openOrder.get("originOrderId"));
		for (int i = 0; i < 10; i++) {
			mockTick(BASE_PRICE);
			Thread.sleep(20);
		}
		assertThat(longPosition()).isEqualTo(1);

		JsonNode account = client.callSuccess("northstar_account_get", Map.of("gatewayId", ACC_GW_ID));
		assertThat(account.path("positions")).hasSize(1);

		Map<String, Object> closeOrder = order("mcp-close-" + UUID.randomUUID(), "SP");
		JsonNode closePreview = client.callSuccess("northstar_trade_prepare_order", Map.of("order", closeOrder));
		client.callSuccess("northstar_trade_submit_order",
				Map.of("order", closeOrder, "confirmationToken", closePreview.path("confirmationToken").asText()));
		awaitWithTicks(BASE_PRICE, () -> longPosition() == 0, "等待持仓清零");
		awaitWithTicks(BASE_PRICE, () -> {
			try {
				return !client.callSuccess("northstar_trade_deals", Map.of("gatewayId", ACC_GW_ID))
						.path("items").isEmpty();
			} catch (Exception e) {
				return false;
			}
		}, "等待成交记录");

		String gateways = client.callSuccess("northstar_gateway_list", Map.of()).toString();
		assertThat(gateways).doesNotContain("settings", "password", "secret");
	}

	@Test
	void marketOrderIsRejectedWhenEstimatedMarginExceedsAvailableFunds() throws Exception {
		createSimGateways();
		client.callSuccess("northstar_sim_money_io", Map.of("gatewayId", ACC_GW_ID, "amount", 1));
		client.callSuccess("northstar_gateway_connect", Map.of("gatewayId", ACC_GW_ID));
		awaitCondition(() -> accMgr.get(Identifier.of(ACC_GW_ID)).accountBalance() > 0, "等待模拟账户就绪");
		awaitWithTicks(BASE_PRICE, () -> mktCenter.lastTick(contract).isPresent(), "等待行情就绪");

		JsonNode result = client.callTool("northstar_trade_submit_order",
				Map.of("order", order("mcp-insufficient-" + UUID.randomUUID(), "BK")));

		assertThat(result.path("isError").asBoolean()).isTrue();
		assertThat(result.path("structuredContent").path("code").asText()).isEqualTo("OPERATION_FAILED");
		assertThat(longPosition()).isZero();
	}

	@Test
	void moduleAndPlaybackLifecycle() throws Exception {
		createSimGateways();
		client.callSuccess("northstar_sim_money_io", Map.of("gatewayId", ACC_GW_ID, "amount", 1000000));
		client.callSuccess("northstar_gateway_connect", Map.of("gatewayId", ACC_GW_ID));
		awaitCondition(() -> accMgr.get(Identifier.of(ACC_GW_ID)).accountBalance() > 0, "等待模拟账户就绪");

		String moduleName = "mcp模组";
		client.callSuccess("northstar_module_create", Map.of("description", moduleDescription(moduleName)));
		client.callSuccess("northstar_module_enable", Map.of("moduleName", moduleName));
		JsonNode modules = client.callSuccess("northstar_module_list", Map.of());
		assertThat(modules.path("items").get(0).path("enabled").asBoolean()).isTrue();
		client.callSuccess("northstar_module_runtime", Map.of("moduleName", moduleName));
		client.callSuccess("northstar_module_disable", Map.of("moduleName", moduleName));
		client.callSuccess("northstar_module_remove", Map.of("moduleName", moduleName));
		assertThat(client.callSuccess("northstar_module_list", Map.of()).path("items")).isEmpty();

		createGateway(login(), playbackGateway());
		assertThat(client.callSuccess("northstar_playback_status", Map.of()).path("state").asText())
				.isEqualTo("INITIAL");
		client.callSuccess("northstar_playback_set_speed", Map.of("interval", 100));
		assertThat(client.callSuccess("northstar_playback_status", Map.of()).path("speed").asInt()).isEqualTo(100);
		client.callSuccess("northstar_playback_set_time", Map.of("timestamp", 1682899200000L));
		client.callSuccess("northstar_playback_pause", Map.of());
		client.callSuccess("northstar_playback_reset", Map.of());
		JsonNode startError = client.callTool("northstar_playback_start", Map.of());
		assertThat(startError.path("isError").asBoolean()).isTrue();
		assertThat(startError.path("structuredContent").path("code").asText()).isEqualTo("OPERATION_FAILED");
	}

	@Test
	void tradePlanModificationIsRestrictedToMcpCreatedPlans() throws Exception {
		createSimGateways();
		String humanPlanId = "ui-plan-" + UUID.randomUUID();
		savePlanThroughUi(tradePlan(humanPlanId, 4900));

		JsonNode updateHuman = client.callTool("northstar_trade_plan_save",
				Map.of("lineTrader", tradePlan(humanPlanId, 4950)));
		assertThat(updateHuman.path("isError").asBoolean()).isTrue();
		assertThat(updateHuman.path("structuredContent").path("code").asText()).isEqualTo("FORBIDDEN");
		JsonNode removeHuman = client.callTool("northstar_trade_plan_remove",
				Map.of("id", humanPlanId, "gatewayId", ACC_GW_ID));
		assertThat(removeHuman.path("structuredContent").path("code").asText()).isEqualTo("FORBIDDEN");

		String mcpPlanId = "mcp-plan-" + UUID.randomUUID();
		client.callSuccess("northstar_trade_plan_save", Map.of("lineTrader", tradePlan(mcpPlanId, 4900)));
		client.callSuccess("northstar_trade_plan_save", Map.of("lineTrader", tradePlan(mcpPlanId, 4950)));
		client.callSuccess("northstar_trade_plan_remove", Map.of("id", mcpPlanId, "gatewayId", ACC_GW_ID));

		String plans = client.callSuccess("northstar_trade_plan_list", Map.of("gatewayId", ACC_GW_ID)).toString();
		assertThat(plans).contains(humanPlanId).doesNotContain(mcpPlanId);
	}

	@Test
	void liveOrderIsBlockedBeforeAnyGatewayCall() throws Exception {
		org.dromara.northstar.gateway.TradeGateway gateway = org.mockito.Mockito.mock(
				org.dromara.northstar.gateway.TradeGateway.class);
		org.dromara.northstar.common.model.GatewayDescription description = org.dromara.northstar.common.model.GatewayDescription
				.builder().gatewayId("liveAcc").channelType(ChannelType.CTP).build();
		org.mockito.Mockito.when(gateway.getDescription()).thenReturn(description);
		accMgr.add(Identifier.of("liveAcc"), new org.dromara.northstar.account.TradeAccount(gateway, mktCenter));

		Map<String, Object> order = order("mcp-live-" + UUID.randomUUID(), "BK");
		order.put("gatewayId", "liveAcc");
		JsonNode result = client.callTool("northstar_trade_prepare_order", Map.of("order", order));
		assertThat(result.path("isError").asBoolean()).isTrue();
		assertThat(result.path("structuredContent").path("code").asText()).isEqualTo("LIVE_TRADING_DISABLED");
		org.mockito.Mockito.verify(gateway, org.mockito.Mockito.never()).connect();
		org.mockito.Mockito.verify(gateway, org.mockito.Mockito.never()).submitOrder(org.mockito.ArgumentMatchers.any());
	}

	private Map<String, Object> tradePlan(String id, double stopLoss) {
		Map<String, Object> plan = new java.util.LinkedHashMap<>();
		plan.put("id", id);
		plan.put("positionDir", "long");
		plan.put("orderPrice", 5000);
		plan.put("stopLossPrice", stopLoss);
		plan.put("takeProfitPrice", 5100);
		plan.put("accountGatewayId", ACC_GW_ID);
		plan.put("contractId", CONTRACT_ID);
		plan.put("contractName", "模拟合约9902");
		plan.put("pricePrecision", 2);
		plan.put("anyPrice", false);
		plan.put("volume", 1);
		plan.put("state", "STANDBY");
		return plan;
	}

	private void savePlanThroughUi(Map<String, Object> plan) throws Exception {
		mvc.perform(authed(login(), post("/northstar/trade/plan")
				.contentType(MediaType.APPLICATION_JSON)
				.content(new JsonMapper().writeValueAsString(plan))))
				.andExpect(status().isOk());
	}

	private void createSimGateways() throws Exception {
		Auth auth = login();
		createGateway(auth, simMarketGateway(MKT_GW_ID));
		createGateway(auth, simTradeGateway(ACC_GW_ID, MKT_GW_ID));
	}

	private Map<String, Object> order(String originOrderId, String action) {
		Map<String, Object> order = new java.util.LinkedHashMap<>();
		order.put("gatewayId", ACC_GW_ID);
		order.put("originOrderId", originOrderId);
		order.put("contractId", CONTRACT_ID);
		order.put("volume", 1);
		order.put("price", 0);
		order.put("action", action);
		order.put("takeProfit", 0);
		order.put("stopLoss", 0);
		return order;
	}

	private ModuleDescription moduleDescription(String name) {
		return ModuleDescription.builder()
				.name(name)
				.type(ModuleType.SPECULATION)
				.usage(ModuleUsage.UAT)
				.weeksOfDataForPreparation(0)
				.moduleCacheDataSize(500)
				.closingPolicy(ClosingPolicy.FIRST_IN_FIRST_OUT)
				.initBalance(10000)
				.defaultVolume(1)
				.orderPlusTick(0)
				.bindedAccounts(List.of(ACC_GW_ID))
				.bindedContracts(List.of(ContractSimpleInfo.builder()
						.id(CONTRACT_ID)
						.name("模拟合约9902")
						.symbol("sim9902")
						.unifiedSymbol("sim9902@SHFE@FUTURES")
						.channelType(ChannelType.SIM)
						.build()))
				.strategySetting(StrategyMetaInfo.builder()
						.name("测试策略")
						.className("org.dromara.northstar.strategy.example.TestStrategy")
						.settings(Collections.emptyList())
						.build())
				.build();
	}

	private double longPosition() {
		return accMgr.get(Identifier.of(ACC_GW_ID))
				.getPosition(PositionDirectionEnum.PD_Long, contract)
				.map(position -> position.position() - position.frozen())
				.orElse(0D);
	}

	private void mockTick(double price) {
		LocalDateTime now = LocalDateTime.now();
		Tick tick = Tick.builder()
				.gatewayId(MKT_GW_ID)
				.channelType(ChannelType.SIM)
				.contract(contract)
				.lastPrice(price).preSettlePrice(price)
				.openPrice(price).highPrice(price).lowPrice(price)
				.askPrice(List.of(price + 1)).bidPrice(List.of(price - 1))
				.askVolume(List.of(0)).bidVolume(List.of(0))
				.tradingDay(now.toLocalDate()).actionDay(now.toLocalDate())
				.actionTime(now.toLocalTime())
				.actionTimestamp(System.currentTimeMillis())
				.type(TickType.MARKET_TICK)
				.build();
		feEngine.emitEvent(NorthstarEventType.TICK, tick);
	}

	private void awaitWithTicks(double price, BooleanSupplier condition, String description) {
		long deadline = System.currentTimeMillis() + AWAIT_TIMEOUT_MS;
		while (System.currentTimeMillis() < deadline) {
			mockTick(price);
			if (condition.getAsBoolean()) {
				return;
			}
			try {
				Thread.sleep(100);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				fail(description + "，等待被中断");
			}
		}
		fail(description + "，超时未满足条件");
	}
}
