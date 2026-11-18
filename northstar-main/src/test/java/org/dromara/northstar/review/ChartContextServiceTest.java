package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.dromara.northstar.app.service.MarketDataService;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.ChartContextVO;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
		when(indicatorCalculator.calculate(any(), any(), any(), any())).thenReturn(List.of());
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
		when(marketDataService.getRangeBars(any(String.class), any(Interval.class), any(), any())).thenReturn(bars);
		when(noteService.findDeal(any(), any(), any(), any(), any()))
				.thenReturn(Optional.of(dealOf(210_000, 270_000)));

		ChartContextVO vo = service.chartContext("acc", "T1", "T2", Interval.M1, List.of(), 1, 1, null, null);

		assertThat(vo.anchorsMatched()).isTrue();
		// before=1 → 修剪掉 60s/120s 两根，开仓点（240s）落在下标1，平仓点（300s）落在下标2
		assertThat(vo.bars()).hasSize(3);
		assertThat(vo.bars().getFirst().time()).isEqualTo(180_000);
		assertThat(vo.openIndex()).isEqualTo(1);
		assertThat(vo.closeIndex()).isEqualTo(2);
	}

	@Test
	void chartContext_shouldFlagAnchorMissWhenBarsDoNotCoverTrade() {
		// K线整体早于成交时刻：锚点未命中，不做修剪，显式标记
		List<Bar> bars = List.of(barAt(60_000), barAt(120_000));
		when(marketDataService.getRangeBars(any(String.class), any(Interval.class), any(), any())).thenReturn(bars);
		when(noteService.findDeal(any(), any(), any(), any(), any()))
				.thenReturn(Optional.of(dealOf(500_000, 600_000)));

		ChartContextVO vo = service.chartContext("acc", "T1", "T2", Interval.M1, List.of(), 1, 1, null, null);

		assertThat(vo.dataAvailable()).isTrue();
		assertThat(vo.anchorsMatched()).isFalse();
		assertThat(vo.openIndex()).isEqualTo(-1);
		assertThat(vo.bars()).hasSize(2);
	}
}
