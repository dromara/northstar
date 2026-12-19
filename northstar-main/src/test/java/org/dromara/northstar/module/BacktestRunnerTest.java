package org.dromara.northstar.module;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.BacktestModuleVO;
import org.dromara.northstar.common.model.ContractChartDescription;
import org.dromara.northstar.common.model.ContractSimpleInfo;
import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.ListValue;
import org.dromara.northstar.common.model.ModuleChartDescription;
import org.dromara.northstar.common.model.ModuleDescription;
import org.dromara.northstar.common.model.TimeValues;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.core.ContractDefinition;
import org.dromara.northstar.common.model.core.Tick;
import org.dromara.northstar.common.model.core.TimeSlot;
import org.dromara.northstar.common.model.core.TradeTimeDefinition;
import org.dromara.northstar.data.IAccountRepository;
import org.dromara.northstar.gateway.mktdata.NorthstarDataSource;
import org.dromara.northstar.strategy.IModule;
import org.dromara.northstar.strategy.IModuleContext;
import org.dromara.northstar.strategy.TradeStrategy;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class BacktestRunnerTest {

	@Test
	void shouldReturnModuleChartDescriptionInTradeDetails() {
		ContractSimpleInfo contract = ContractSimpleInfo.builder()
				.id("ao0000@SHFE@FUTURES@PLAYBACK")
				.name("氧化铝指数")
				.build();
		ModuleChartDescription chartDescription = ModuleChartDescription.builder()
				.data(Map.of(Interval.M1, List.of(chart(contract, new String[] {"close"}, timeValues(1000, 100)))))
				.strategyInfos(List.of())
				.build();
		IModuleContext ctx = mock(IModuleContext.class);
		when(ctx.getModuleDescription()).thenReturn(ModuleDescription.builder().name("testModule").build());
		when(ctx.getChartDescription()).thenReturn(chartDescription);
		IModule module = mock(IModule.class);
		when(module.getModuleContext()).thenReturn(ctx);
		IAccountRepository accountRepo = mock(IAccountRepository.class);
		when(accountRepo.findDealRecords("testModule")).thenReturn(List.of());
		BacktestRunner runner = BacktestRunner.builder()
				.moduleList(List.of(module))
				.accountRepo(accountRepo)
				.build();

		var result = runner.getBacktestModuleTradeDetails("testModule");

		assertThat(result.getChartData().getData().get(Interval.M1)).hasSize(1);
		assertThat(result.getChartData().getData().get(Interval.M15)).isEmpty();
	}

	@Test
	void shouldReturnNullProfitLossRatioWhenNoLosingDeal() {
		// 全胜（无亏损）时盈亏比数学上为 +∞，统一以 null 表达（口径同 RLTrainingRunner.profitFactor）
		BacktestRunner runner = runnerWithDeals(List.of(
				DealRecord.builder().dealProfit(200).transactionFee(10).build(),
				DealRecord.builder().dealProfit(100).transactionFee(10).build()));

		List<BacktestModuleVO> result = runner.getBacktestModule();

		assertThat(result).hasSize(1);
		assertThat(result.get(0).getProfitLossRatio()).isNull();
		assertThat(result.get(0).getWinRate()).isEqualTo(1.0);
		assertThat(result.get(0).getTotalTrades()).isEqualTo(2);
	}

	@Test
	void shouldReturnNullProfitLossRatioWhenNoDeal() {
		BacktestRunner runner = runnerWithDeals(List.of());

		BacktestModuleVO result = runner.getBacktestModule().get(0);

		assertThat(result.getProfitLossRatio()).isNull();
		assertThat(result.getWinRate()).isEqualTo(0);
	}

	@Test
	void shouldComputeProfitLossRatioWithLosses() {
		// 平均盈利 300 / 平均亏损 100 = 3.0
		BacktestRunner runner = runnerWithDeals(List.of(
				DealRecord.builder().dealProfit(300).transactionFee(10).build(),
				DealRecord.builder().dealProfit(-100).transactionFee(10).build()));

		BacktestModuleVO result = runner.getBacktestModule().get(0);

		assertThat(result.getProfitLossRatio()).isEqualTo(3.0);
		assertThat(result.getWinRate()).isEqualTo(0.5);
	}

	@Test
	void shouldFeedStartDateTicksOnlyOnceAfterPreload() throws Exception {
		LocalDate preloadDate = LocalDate.of(2024, 1, 1);
		LocalDate startDate = LocalDate.of(2024, 1, 2);
		Contract contract = Contract.builder()
				.contractId("rb0000@SHFE@FUTURES@PLAYBACK")
				.unifiedSymbol("rb0000@SHFE@FUTURES")
				.symbol("rb0000")
				.name("螺纹钢指数")
				.gatewayId("PLAYBACK")
				.priceTick(1)
				.channelType(ChannelType.PLAYBACK)
				.contractDefinition(ContractDefinition.builder()
						.tradeTimeDef(TradeTimeDefinition.builder()
								.timeSlots(List.of(TimeSlot.builder()
										.start(LocalTime.of(9, 0))
										.end(LocalTime.of(15, 0))
										.build()))
								.build())
						.build())
				.build();
		Bar preloadBar = backtestBar(contract, preloadDate);
		Bar startBar = backtestBar(contract, startDate);
		NorthstarDataSource dataSource = mock(NorthstarDataSource.class);
		when(dataSource.getData(eq(contract), eq(Interval.M1), any(LocalDate.class), any(LocalDate.class)))
				.thenAnswer(invocation -> {
					LocalDate from = invocation.getArgument(2);
					LocalDate to = invocation.getArgument(3);
					return List.of(preloadBar, startBar).stream()
							.filter(bar -> !bar.actionDay().isBefore(from) && !bar.actionDay().isAfter(to))
							.sorted((left, right) -> Long.compare(right.actionTimestamp(), left.actionTimestamp()))
							.toList();
				});

		IModule module = mock(IModule.class);
		IModuleContext context = mock(IModuleContext.class);
		TradeStrategy strategy = mock(TradeStrategy.class);
		when(module.getModuleContext()).thenReturn(context);
		when(context.getModuleDescription()).thenReturn(ModuleDescription.builder().name("test-module").build());
		when(context.getStrategy()).thenReturn(strategy);
		IAccountRepository accountRepo = mock(IAccountRepository.class);
		Map<Contract, List<IModule>> contractModules = new HashMap<>();
		contractModules.put(contract, List.of(module));
		BacktestRunner runner = BacktestRunner.builder()
				.dataSource(dataSource)
				.contractModulesMap(contractModules)
				.moduleList(List.of(module))
				.accountRepo(accountRepo)
				.preloadDate(preloadDate)
				.fromDate(startDate)
				.toDate(startDate)
				.build();

		runner.execute();
		AtomicBoolean running = (AtomicBoolean) ReflectionTestUtils.getField(runner, "isRunning");
		long deadline = System.currentTimeMillis() + 5000;
		while (running.get() && System.currentTimeMillis() < deadline) {
			Thread.sleep(10);
		}
		assertThat(running.get()).isFalse();

		ArgumentCaptor<Tick> captor = ArgumentCaptor.forClass(Tick.class);
		verify(context, atLeastOnce()).onTick(captor.capture());
		List<Tick> startDateTicks = captor.getAllValues().stream()
				.filter(tick -> tick.actionDay().equals(startDate))
				.toList();
		assertThat(startDateTicks).hasSize(4);
		assertThat(startDateTicks).extracting(Tick::actionTimestamp).doesNotHaveDuplicates();
	}

	private static Bar backtestBar(Contract contract, LocalDate date) {
		LocalTime actionTime = LocalTime.of(10, 1);
		return Bar.builder()
				.gatewayId("PLAYBACK")
				.contract(contract)
				.actionDay(date)
				.actionTime(actionTime)
				.tradingDay(date)
				.actionTimestamp(date.atTime(actionTime).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
				.openPrice(3000)
				.highPrice(3010)
				.lowPrice(2990)
				.closePrice(3005)
				.volume(100)
				.volumeDelta(100)
				.openInterestDelta(4)
				.interval(Interval.M1)
				.channelType(ChannelType.PLAYBACK)
				.build();
	}

	private BacktestRunner runnerWithDeals(List<DealRecord> deals) {
		Contract contract = Contract.builder()
				.contractId("rb0000@SHFE@FUTURES@PLAYBACK")
				.unifiedSymbol("rb0000@SHFE@FUTURES")
				.symbol("rb0000")
				.name("螺纹钢指数")
				.build();
		IModuleContext ctx = mock(IModuleContext.class);
		when(ctx.getModuleDescription()).thenReturn(ModuleDescription.builder()
				.name("testModule").initBalance(100_000).build());
		when(ctx.bindedContracts()).thenReturn(List.of(contract));
		when(ctx.getDefaultVolume()).thenReturn(1.0);
		ModuleAccount account = mock(ModuleAccount.class);
		when(account.getPositions()).thenReturn(List.of());
		when(ctx.getModuleAccount()).thenReturn(account);
		IModule module = mock(IModule.class);
		when(module.getModuleContext()).thenReturn(ctx);
		IAccountRepository accountRepo = mock(IAccountRepository.class);
		when(accountRepo.findDealRecords("testModule")).thenReturn(deals);
		return BacktestRunner.builder()
				.moduleList(List.of(module))
				.accountRepo(accountRepo)
				.fromDate(LocalDate.of(2024, 1, 1))
				.toDate(LocalDate.of(2024, 2, 1))
				.build();
	}

	@Test
	void shouldMergeChartSectionsByIntervalContractAndTimestamp() {
		ContractSimpleInfo contract = ContractSimpleInfo.builder()
				.id("ao0000@SHFE@FUTURES@PLAYBACK")
				.name("氧化铝指数")
				.symbol("ao0000")
				.build();
		ContractChartDescription firstSection = chart(contract, new String[] {"close", "EMA10"},
				timeValues(1000, 100, 99.5), timeValues(2000, 101, 100));
		ContractChartDescription secondSection = chart(contract, new String[] {"close", "EMA10"},
				timeValues(2000, 102, 100.5), timeValues(3000, 103, 101.5));
		List<ListValue> strategyInfos = List.of(ListValue.builder().name("info").build());

		ModuleChartDescription result = BacktestRunner.mergeChartDescriptions(List.of(
				ModuleChartDescription.builder()
						.data(Map.of(Interval.M1, List.of(firstSection)))
						.build(),
				ModuleChartDescription.builder()
						.data(Map.of(Interval.M1, List.of(secondSection)))
						.strategyInfos(strategyInfos)
						.build()));

		ContractChartDescription merged = result.getData().get(Interval.M1).getFirst();
		assertThat(merged.getFields()).containsExactly("close", "EMA10");
		assertThat(merged.getTimedValues()).extracting(TimeValues::getTimestamp)
				.containsExactly(1000L, 2000L, 3000L);
		assertThat(merged.getTimedValues().get(1).getValues()).containsExactly(102D, 100.5D);
		assertThat(result.getStrategyInfos()).isEqualTo(strategyInfos);
		assertThat(result.getData().get(Interval.M15)).isEmpty();
	}

	private ContractChartDescription chart(ContractSimpleInfo contract, String[] fields, TimeValues... values) {
		return ContractChartDescription.builder()
				.contract(contract)
				.fields(fields)
				.indicators(List.of())
				.timedValues(List.of(values))
				.build();
	}

	private TimeValues timeValues(long timestamp, double... values) {
		return TimeValues.builder()
				.timestamp(timestamp)
				.values(Arrays.stream(values).boxed().toArray(Double[]::new))
				.build();
	}
}
