package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.dromara.northstar.app.service.MarketDataService;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.ChartContextVO;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import xyz.redtorch.pb.CoreEnum.DirectionEnum;
import xyz.redtorch.pb.CoreField.ContractField;
import xyz.redtorch.pb.CoreField.TradeField;

class ChartContextServiceTest {

	private static final String CONTRACT_ID = "rb2505@SHFE@FUTURES@CTP";

	private MarketDataService marketDataService;
	private MarketCenter marketCenter;
	private ReviewNoteService noteService;
	private IndicatorSeriesCalculator indicatorCalculator;
	private ChartContextService service;

	@BeforeEach
	void setUp() {
		marketDataService = mock(MarketDataService.class);
		marketCenter = mock(MarketCenter.class);
		noteService = mock(ReviewNoteService.class);
		indicatorCalculator = mock(IndicatorSeriesCalculator.class);
		service = new ChartContextService();
		ReflectionTestUtils.setField(service, "marketDataService", marketDataService);
		ReflectionTestUtils.setField(service, "marketCenter", marketCenter);
		ReflectionTestUtils.setField(service, "noteService", noteService);
		ReflectionTestUtils.setField(service, "indicatorCalculator", indicatorCalculator);
		IContract iContract = mock(IContract.class);
		when(iContract.contract()).thenReturn(Contract.builder()
				.contractId(CONTRACT_ID).priceTick(1).multiplier(10).build());
		when(marketCenter.getContract(any(Identifier.class))).thenReturn(iContract);
		when(indicatorCalculator.calculate(any(), any(), any(List.class), any(), any())).thenReturn(List.of());
	}

	private static DealRecord dealOf(long openTs, long closeTs) {
		ContractField contract = ContractField.newBuilder().setContractId(CONTRACT_ID).build();
		TradeField open = TradeField.newBuilder().setTradeId("T1").setContract(contract)
				.setDirection(DirectionEnum.D_Buy).setTradeTimestamp(openTs).build();
		TradeField close = TradeField.newBuilder().setTradeId("T2").setContract(contract)
				.setDirection(DirectionEnum.D_Sell).setTradeTimestamp(closeTs).build();
		return DealRecord.builder().accountName("acc")
				.openTrade(open.toByteArray()).closeTrade(close.toByteArray())
				.build();
	}

	private static Bar barAt(long actionTimestamp) {
		return Bar.builder().actionTimestamp(actionTimestamp)
				.openPrice(100).highPrice(101).lowPrice(99).closePrice(100).build();
	}

	@Test
	void chartContext_shouldAnchorOnBarContainingTrade() {
		// K线归属（收盘）时刻为 60s/120s/180s/240s/300s；210s 的成交属于 240s 那根，270s 的成交属于 300s 那根
		List<Bar> bars = List.of(barAt(60_000), barAt(120_000), barAt(180_000), barAt(240_000), barAt(300_000));
		when(marketDataService.getRangeBars(any(String.class), any(Interval.class), any(), any())).thenReturn(bars, List.of());
		when(noteService.findDeal(any(), any(), any(), any(), any()))
				.thenReturn(Optional.of(dealOf(210_000, 270_000)));

		ChartContextVO vo = service.chartContext("acc", "T1", "T2", Interval.M1, List.of(), 1, 1, null, null);

		assertThat(vo.anchorsMatched()).isTrue();
		// before=1 → 修剪掉 60s/120s 两根，开仓点（240s）落在下标1，平仓点（300s）落在下标2
		assertThat(vo.chart().bars()).hasSize(3);
		assertThat(vo.chart().bars().getFirst().getTimestamp()).isEqualTo(180_000);
		assertThat(vo.openIndex()).isEqualTo(1);
		assertThat(vo.closeIndex()).isEqualTo(2);
	}

	@Test
	void chartContext_shouldFlagAnchorMissWhenBarsDoNotCoverTrade() {
		// K线整体早于成交时刻：锚点未命中，不做修剪，显式标记
		List<Bar> bars = List.of(barAt(60_000), barAt(120_000));
		when(marketDataService.getRangeBars(any(String.class), any(Interval.class), any(), any()))
				.thenReturn(bars, List.of());
		when(noteService.findDeal(any(), any(), any(), any(), any()))
				.thenReturn(Optional.of(dealOf(500_000, 600_000)));

		ChartContextVO vo = service.chartContext("acc", "T1", "T2", Interval.M1, List.of(), 1, 1, null, null);

		assertThat(vo.dataAvailable()).isTrue();
		assertThat(vo.anchorsMatched()).isFalse();
		assertThat(vo.openIndex()).isEqualTo(-1);
		assertThat(vo.chart().bars()).hasSize(2);
	}

	@Test
	void recentChart_shouldTrimToLatestBars() {
		// 模拟一次取回 500 根，要求最近 300 根时修剪为最近 300 根
		List<Bar> bars = new ArrayList<>();
		for(int i = 0; i < 500; i++) {
			bars.add(barAt(60_000L * i));
		}
		when(marketDataService.getRangeBars(anyString(), any(Interval.class), anyLong(), anyLong()))
				.thenReturn(bars);

		ChartVO chart = service.recentChart(CONTRACT_ID, Interval.M1, 300, List.of());

		assertThat(chart.bars()).hasSize(300);
		assertThat(chart.bars().getLast().getTimestamp()).isEqualTo(60_000L * 499);
	}

	@Test
	void fetchRecentBarsShouldUseNonOverlappingBackwardPages() {
		when(marketDataService.getRangeBars(anyString(), any(Interval.class), anyLong(), anyLong()))
				.thenReturn(List.of());

		service.fetchRecentBars(CONTRACT_ID, Interval.M1, 10);

		ArgumentCaptor<Long> fromCaptor = ArgumentCaptor.forClass(Long.class);
		ArgumentCaptor<Long> toCaptor = ArgumentCaptor.forClass(Long.class);
		Mockito.verify(marketDataService, Mockito.times(12)).getRangeBars(anyString(), any(Interval.class),
				fromCaptor.capture(), toCaptor.capture());
		List<Long> fromValues = fromCaptor.getAllValues();
		List<Long> toValues = toCaptor.getAllValues();
		for (int i = 1; i < fromValues.size(); i++) {
			assertThat(toValues.get(i)).isEqualTo(fromValues.get(i - 1));
		}
	}

	@Test
	void recentChart_shouldRejectInvalidArgs() {
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> service.recentChart("", Interval.M1, 0, List.of()));
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> service.recentChart(CONTRACT_ID, null, 0, List.of()));
		// 历史行情不可用时明确报错
		when(marketDataService.getRangeBars(anyString(), any(Interval.class), anyLong(), anyLong()))
				.thenReturn(List.of());
		org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
				() -> service.recentChart(CONTRACT_ID, Interval.M1, 0, List.of()));
	}

	@Test
	@SuppressWarnings("unchecked")
	void recentChart_shouldWarmUpIndicatorsBeyondVisibleWindow() {
		// 取回 450 根：可见窗口仍为最近 300 根，指标在含 150 根暖机前缀的完整序列上计算
		List<Bar> bars = new ArrayList<>();
		for(int i = 0; i < 450; i++) {
			bars.add(barAt(60_000L * i));
		}
		when(marketDataService.getRangeBars(anyString(), any(Interval.class), anyLong(), anyLong()))
				.thenReturn(bars);

		service.recentChart(CONTRACT_ID, Interval.M1, 300, List.of());

		ArgumentCaptor<List<Bar>> barsCaptor = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<Long> cutoffCaptor = ArgumentCaptor.forClass(Long.class);
		Mockito.verify(indicatorCalculator).calculate(any(), any(), barsCaptor.capture(), any(), cutoffCaptor.capture());
		assertThat(barsCaptor.getValue()).hasSize(450);
		// 指标输出截止为可见窗口首根（第150根，时间戳 60000*150）
		assertThat(cutoffCaptor.getValue()).isEqualTo(60_000L * 150);
	}

	@Test
	@SuppressWarnings("unchecked")
	void chartContext_shouldComputeIndicatorsOverFullSeriesWithCutoff() {
		// 锚点命中修剪显示窗口，但指标在完整取数序列上计算（修剪前的序列天然构成暖机前缀）
		List<Bar> bars = List.of(barAt(60_000), barAt(120_000), barAt(180_000), barAt(240_000), barAt(300_000));
		when(marketDataService.getRangeBars(any(String.class), any(Interval.class), any(), any())).thenReturn(bars, List.of());
		when(noteService.findDeal(any(), any(), any(), any(), any()))
				.thenReturn(Optional.of(dealOf(210_000, 270_000)));

		service.chartContext("acc", "T1", "T2", Interval.M1, List.of(), 1, 1, null, null);

		ArgumentCaptor<List<Bar>> barsCaptor = ArgumentCaptor.forClass(List.class);
		ArgumentCaptor<Long> cutoffCaptor = ArgumentCaptor.forClass(Long.class);
		Mockito.verify(indicatorCalculator).calculate(any(), any(), barsCaptor.capture(), any(), cutoffCaptor.capture());
		assertThat(barsCaptor.getValue()).hasSize(5);
		// 显示窗口首根为 180s，指标输出截止为该时间戳
		assertThat(cutoffCaptor.getValue()).isEqualTo(180_000L);
	}
}
