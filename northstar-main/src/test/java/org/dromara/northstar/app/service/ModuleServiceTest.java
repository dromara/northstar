package org.dromara.northstar.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.dromara.northstar.account.AccountManager;
import org.dromara.northstar.account.GatewayManager;
import org.dromara.northstar.account.TradeAccount;
import org.dromara.northstar.app.restful.SseStreamController;
import org.dromara.northstar.common.IDataSource;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.ModuleType;
import org.dromara.northstar.common.constant.ModuleUsage;
import org.dromara.northstar.common.model.ContractSimpleInfo;
import org.dromara.northstar.common.model.GatewayDescription;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.ModuleDescription;
import org.dromara.northstar.common.model.ModuleRuntimeDescription;
import org.dromara.northstar.common.model.ModuleVO;
import org.dromara.northstar.common.model.StrategyMetaInfo;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.core.ContractDefinition;
import org.dromara.northstar.common.model.core.TimeSlot;
import org.dromara.northstar.common.model.core.TradeTimeDefinition;
import org.dromara.northstar.data.IAccountRepository;
import org.dromara.northstar.data.IMarketDataRepository;
import org.dromara.northstar.data.IModuleRepository;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.TradeGateway;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.dromara.northstar.module.ModuleContext;
import org.dromara.northstar.module.ModuleManager;
import org.dromara.northstar.module.TradeModule;
import org.dromara.northstar.strategy.example.BeginnerExampleStrategy;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.web.client.ResourceAccessException;

import com.alibaba.fastjson2.JSONObject;
import com.google.common.collect.HashBasedTable;

import xyz.redtorch.pb.CoreEnum.ExchangeEnum;
import xyz.redtorch.pb.CoreEnum.ProductClassEnum;

class ModuleServiceTest {

	private static final String MODULE_NAME = "test-module";
	private static final String CONTRACT_ID = "rb0000@SHFE@FUTURES@CTP";
	private static final String UNIFIED_SYMBOL = "rb0000@SHFE@FUTURES";

	@Test
	void profitLossRatioFollowsNullConvention() {
		assertNull(ModuleService.profitLossRatio(150, 0), "无亏损（含全胜与零交易）时盈亏比为 null");
		assertEquals(1.5, ModuleService.profitLossRatio(150, 100), 1e-9);
		assertEquals(0.0, ModuleService.profitLossRatio(0, 100), 1e-9);
		assertNull(ModuleService.profitLossRatio(0, 0), "无亏损且无盈利时同样不可比");
	}

	@Test
	void startupDataLoadFailureShouldPreserveModuleAndTradingHistory() throws Exception {
		IModuleRepository moduleRepo = mock(IModuleRepository.class);
		IAccountRepository accountRepo = mock(IAccountRepository.class);
		IMarketDataRepository marketDataRepo = mock(IMarketDataRepository.class);
		MarketCenter marketCenter = mock(MarketCenter.class);
		SseStreamController sseController = mock(SseStreamController.class);
		IDataSource dataSource = mock(IDataSource.class);
		IContract contract = mock(IContract.class);
		when(contract.contract()).thenReturn(contract(dataSource));
		when(contract.dataSource()).thenReturn(dataSource);
		when(contract.name()).thenReturn("螺纹钢指数");
		when(marketCenter.getContract(any(Identifier.class))).thenReturn(contract);
		when(dataSource.getData(any(Contract.class), eq(Interval.M1), anyLong(), anyLong()))
				.thenThrow(new ResourceAccessException("模拟数据服务超时"));
		when(accountRepo.findHoldingTrades(MODULE_NAME)).thenReturn(HashBasedTable.create());

		ModuleDescription description = moduleDescription();
		when(moduleRepo.findAllSettings()).thenReturn(List.of(description));
		when(moduleRepo.findRuntimeByName(MODULE_NAME)).thenReturn(ModuleRuntimeDescription.builder()
				.moduleName(MODULE_NAME)
				.storeObject(new JSONObject())
				.build());

		ModuleService service = new ModuleService();
		ReflectionTestUtils.setField(service, "moduleMgr", new ModuleManager());
		ReflectionTestUtils.setField(service, "gatewayMgr", mock(GatewayManager.class));
		ReflectionTestUtils.setField(service, "accountMgr", mock(AccountManager.class));
		ReflectionTestUtils.setField(service, "moduleRepo", moduleRepo);
		ReflectionTestUtils.setField(service, "mdRepo", marketDataRepo);
		ReflectionTestUtils.setField(service, "accountRepo", accountRepo);
		ReflectionTestUtils.setField(service, "mktCenter", marketCenter);
		ReflectionTestUtils.setField(service, "sseController", sseController);

		service.run();

		verify(dataSource).getData(any(Contract.class), eq(Interval.M1), anyLong(), anyLong());
		verify(moduleRepo, never()).deleteSettingsByName(MODULE_NAME);
		verify(moduleRepo, never()).deleteRuntimeByName(MODULE_NAME);
		verify(accountRepo, never()).removeDealRecords(MODULE_NAME);
		verify(accountRepo, never()).removeHoldingTrades(MODULE_NAME);
	}

	@Test
	void moduleResetShouldRemoveModuleWithinTransaction() throws Exception {
		PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
		TransactionStatus status = mock(TransactionStatus.class);
		when(transactionManager.getTransaction(any())).thenReturn(status);
		ModuleService service = spy(new ModuleService());
		ReflectionTestUtils.setField(service, "transactionManager", transactionManager);
		AccountManager accountMgr = mock(AccountManager.class);
		TradeAccount account = mock(TradeAccount.class);
		TradeGateway gateway = mock(TradeGateway.class);
		when(accountMgr.get(any(Identifier.class))).thenReturn(account);
		when(account.getTradeGateway()).thenReturn(gateway);
		when(gateway.getDescription()).thenReturn(GatewayDescription.builder().channelType(ChannelType.CTP).build());
		ReflectionTestUtils.setField(service, "accountMgr", accountMgr);
		ModuleDescription description = moduleDescription();
		description.setBindedAccounts(List.of("test-account"));
		ModuleVO expected = ModuleVO.builder().description(description).build();
		doNothing().when(service).removeModule(MODULE_NAME);
		doReturn(expected).when(service).createModule(description);

		assertThat(service.updateModule(description, true)).isSameAs(expected);

		InOrder order = inOrder(transactionManager, service);
		order.verify(transactionManager).getTransaction(any());
		order.verify(service).removeModule(MODULE_NAME);
		order.verify(transactionManager).commit(status);
	}

	@Test
	void moduleWarmupShouldDeduplicateRemoteAndLocalBars() {
		IMarketDataRepository marketDataRepo = mock(IMarketDataRepository.class);
		IDataSource dataSource = mock(IDataSource.class);
		IContract contract = mock(IContract.class);
		TradeModule module = mock(TradeModule.class);
		ModuleContext context = mock(ModuleContext.class);
		Contract contractModel = contract(dataSource);
		when(contract.contract()).thenReturn(contractModel);
		when(contract.dataSource()).thenReturn(dataSource);
		when(contract.name()).thenReturn("螺纹钢指数");
		when(module.getModuleContext()).thenReturn(context);

		LocalDate today = LocalDate.now();
		long timestamp = today.atTime(10, 1).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
		Bar bar = Bar.builder()
				.gatewayId("CTP")
				.contract(contractModel)
				.actionDay(today)
				.actionTime(LocalTime.of(10, 1))
				.tradingDay(today)
				.actionTimestamp(timestamp)
				.openPrice(3000)
				.highPrice(3010)
				.lowPrice(2990)
				.closePrice(3005)
				.volume(100)
				.volumeDelta(10)
				.interval(Interval.M1)
				.channelType(ChannelType.CTP)
				.build();
		when(dataSource.getData(eq(contractModel), eq(Interval.M1), anyLong(), anyLong()))
				.thenReturn(List.of(bar));
		when(marketDataRepo.loadBars(eq(contract), any(LocalDate.class), any(LocalDate.class)))
				.thenReturn(List.of(bar));

		ModuleService service = new ModuleService();
		ReflectionTestUtils.setField(service, "mdRepo", marketDataRepo);
		ReflectionTestUtils.invokeMethod(service, "loadDataForInit", contract, 1, module);

		ArgumentCaptor<Bar> captor = ArgumentCaptor.forClass(Bar.class);
		verify(context, atLeastOnce()).onBar(captor.capture());
		assertThat(captor.getAllValues().stream()
				.filter(value -> value.interval() == Interval.M1)
				.mapToLong(Bar::actionTimestamp))
				.containsExactly(timestamp);
	}

	private static ModuleDescription moduleDescription() {
		return ModuleDescription.builder()
				.name(MODULE_NAME)
				.type(ModuleType.SPECULATION)
				.usage(ModuleUsage.PROD)
				.weeksOfDataForPreparation(1)
				.moduleCacheDataSize(10)
				.initBalance(100_000)
				.bindedAccounts(List.of())
				.bindedContracts(List.of(ContractSimpleInfo.builder()
						.id(CONTRACT_ID)
						.unifiedSymbol(UNIFIED_SYMBOL)
						.build()))
				.strategySetting(StrategyMetaInfo.builder()
						.name("测试策略")
						.className(BeginnerExampleStrategy.class.getName())
						.settings(new BeginnerExampleStrategy.InitParams().getMetaInfo())
						.build())
				.build();
	}

	private static Contract contract(IDataSource dataSource) {
		return Contract.builder()
				.contractId(CONTRACT_ID)
				.unifiedSymbol(UNIFIED_SYMBOL)
				.symbol("rb0000")
				.name("螺纹钢指数")
				.fullName("螺纹钢指数")
				.gatewayId("CTP")
				.exchange(ExchangeEnum.SHFE)
				.productClass(ProductClassEnum.FUTURES)
				.channelType(ChannelType.CTP)
				.priceTick(1)
				.multiplier(10)
				.contractDefinition(ContractDefinition.builder()
						.dataSource(dataSource)
						.marginRatio(0.1)
						.tradeTimeDef(TradeTimeDefinition.builder()
								.timeSlots(List.of(TimeSlot.builder()
										.start(LocalTime.of(9, 0))
										.end(LocalTime.of(15, 0))
										.build()))
								.build())
						.build())
				.build();
	}
}
