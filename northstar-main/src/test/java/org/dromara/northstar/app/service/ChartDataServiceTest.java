package org.dromara.northstar.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.IndicatorVO;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.dromara.northstar.review.IndicatorSeriesCalculator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ChartDataServiceTest {

	@Mock
	MarketDataService marketDataService;

	@Mock
	PlaybackService playbackService;

	@Mock
	MarketCenter marketCenter;

	@Mock
	IContract icontract;

	ChartDataService service;

	private static final String CONTRACT_ID = "ao0000@SHFE@FUTURES@CTP";

	private static final Contract CONTRACT = Contract.builder()
			.contractId(CONTRACT_ID)
			.unifiedSymbol("ao0000@SHFE@FUTURES")
			.symbol("ao0000")
			.build();

	private static final long BASE = 1_700_000_000_000L;

	private static List<Bar> bars(int count) {
		List<Bar> bars = new ArrayList<>();
		for(int i = 0; i < count; i++) {
			double price = 2600 + i;
			bars.add(Bar.builder()
					.contract(CONTRACT)
					.actionDay(LocalDate.of(2023, 11, 14))
					.actionTime(LocalTime.of(9, 0).plusMinutes(i))
					.tradingDay(LocalDate.of(2023, 11, 14))
					.actionTimestamp(BASE + i * 60_000L)
					.openPrice(price)
					.highPrice(price + 5)
					.lowPrice(price - 5)
					.closePrice(price + 1)
					.volumeDelta(1000)
					.openInterest(8000)
					.build());
		}
		return bars;
	}

	@BeforeEach
	void setup() {
		service = new ChartDataService();
		ReflectionTestUtils.setField(service, "marketDataService", marketDataService);
		ReflectionTestUtils.setField(service, "playbackService", playbackService);
		ReflectionTestUtils.setField(service, "marketCenter", marketCenter);
		ReflectionTestUtils.setField(service, "indicatorCalculator", new IndicatorSeriesCalculator());
		Mockito.lenient().when(marketCenter.getContract(Identifier.of(CONTRACT_ID))).thenReturn(icontract);
		Mockito.lenient().when(icontract.contract()).thenReturn(CONTRACT);
	}

	@Test
	void chartShouldWarmUpIndicatorsAndTrimVisibleWindow() {
		List<Bar> allBars = bars(300);
		long fromTime = allBars.get(150).actionTimestamp();
		List<IndicatorSpec> specs = List.of(new IndicatorSpec("MACD", Map.of()));
		when(marketDataService.getRangeBars(eq(CONTRACT_ID), eq(Interval.M1), anyLong(), anyLong()))
				.thenReturn(allBars);

		ChartVO vo = service.chart(CONTRACT_ID, Interval.M1, fromTime, null, specs);

		// 取数窗口按暖机长度向前扩展（M1：max(4天, 150分钟) = 4天）
		ArgumentCaptor<Long> startCaptor = ArgumentCaptor.forClass(Long.class);
		Mockito.verify(marketDataService).getRangeBars(eq(CONTRACT_ID), eq(Interval.M1), startCaptor.capture(), anyLong());
		assertThat(startCaptor.getValue()).isEqualTo(fromTime - TimeUnit.DAYS.toMillis(4));

		// 展示K线裁剪到请求窗口（与 getRangeBars 的 > from 口径一致），共149根
		assertThat(vo.bars()).hasSize(149);
		assertThat(vo.bars().getFirst().getTimestamp()).isEqualTo(allBars.get(151).actionTimestamp());

		// 指标序列同样裁剪：首个点落在第一根可见K线上；因暖机收敛，DIF 不再是播种假零值
		IndicatorVO dif = vo.indicators().stream()
				.filter(ind -> ind.metadata().getName().equals("DIFF"))
				.findFirst().orElseThrow();
		assertThat(dif.data()).hasSize(149);
		assertThat(dif.data().getFirst().getTimestamp()).isEqualTo(allBars.get(151).actionTimestamp());
		assertThat(dif.data().getFirst().getValue()).isNotEqualTo(0);
		// 与全序列直接重算的同时间戳取值一致（证明暖机段参与了计算）
		IndicatorSeriesCalculator calculator = new IndicatorSeriesCalculator();
		List<IndicatorVO> full = calculator.calculate(CONTRACT, Interval.M1, allBars, specs);
		IndicatorVO fullDif = full.stream()
				.filter(ind -> ind.metadata().getName().equals("DIFF"))
				.findFirst().orElseThrow();
		assertThat(dif.data()).containsExactlyElementsOf(fullDif.data().subList(151, 300));
	}

	@Test
	void playbackRangeChartShouldWarmUpAndTrim() {
		List<Bar> allBars = bars(300);
		long from = allBars.get(150).actionTimestamp();
		long to = allBars.get(299).actionTimestamp();
		when(playbackService.getRangeBars(eq(CONTRACT_ID), eq(Interval.M1), anyLong(), eq(to)))
				.thenReturn(allBars);

		ChartVO vo = service.playbackChart(CONTRACT_ID, Interval.M1, from, to,
				List.of(new IndicatorSpec("EMA", Map.of("period", 26))));

		ArgumentCaptor<Long> startCaptor = ArgumentCaptor.forClass(Long.class);
		Mockito.verify(playbackService).getRangeBars(eq(CONTRACT_ID), eq(Interval.M1), startCaptor.capture(), eq(to));
		assertThat(startCaptor.getValue()).isEqualTo(from - TimeUnit.DAYS.toMillis(4));

		assertThat(vo.bars()).hasSize(149);
		assertThat(vo.indicators().getFirst().data()).hasSize(149);
		assertThat(vo.indicators().getFirst().data().getFirst().getTimestamp())
				.isEqualTo(allBars.get(151).actionTimestamp());
	}

	@Test
	void playbackRangeChartShouldNotReturnWarmupIndicatorsWhenVisibleWindowIsEmpty() {
		List<Bar> warmupBars = bars(300);
		long from = 1_733_801_460_000L;
		long to = 1_733_808_600_000L;
		when(playbackService.getRangeBars(eq(CONTRACT_ID), eq(Interval.M1), anyLong(), eq(to)))
				.thenReturn(warmupBars);

		ChartVO vo = service.playbackChart(CONTRACT_ID, Interval.M1, from, to, List.of(
				new IndicatorSpec("EMA", Map.of("period", 20)),
				new IndicatorSpec("MACD", Map.of("short", 12, "long", 26, "signal", 9)),
				new IndicatorSpec("BOLL", Map.of("period", 20, "multiplier", 2))));

		assertThat(vo.bars()).isEmpty();
		assertThat(vo.indicators()).isEmpty();
	}

	@Test
	void playbackPreloadChartUsesFullSeriesWithoutTrim() {
		List<Bar> allBars = bars(60);
		when(playbackService.getPreloadBars(CONTRACT_ID, Interval.M1)).thenReturn(allBars);

		ChartVO vo = service.playbackChart(CONTRACT_ID, Interval.M1, null, null,
				List.of(new IndicatorSpec("VOL", Map.of())));

		assertThat(vo.bars()).hasSize(60);
		assertThat(vo.indicators().getFirst().data()).hasSize(60);
	}

	@Test
	void shouldParseBlankSpecsAsEmpty() {
		assertThat(ChartDataService.parseSpecs(null)).isEmpty();
		assertThat(ChartDataService.parseSpecs("")).isEmpty();
		assertThat(ChartDataService.parseSpecs("  ")).isEmpty();
	}

	@Test
	void shouldParseSpecsJson() {
		List<IndicatorSpec> specs = ChartDataService.parseSpecs(
				"[{\"type\":\"MA\",\"params\":{\"p1\":20}},{\"type\":\"VOL\"}]");
		assertThat(specs).hasSize(2);
		assertThat(specs.getFirst().type()).isEqualTo("MA");
		assertThat(specs.getFirst().params()).containsEntry("p1", 20);
		assertThat(specs.get(1).type()).isEqualTo("VOL");
	}

	@Test
	void shouldRejectIllegalSpecsJson() {
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> ChartDataService.parseSpecs("not-a-json"))
				.isInstanceOf(IllegalArgumentException.class);
	}
}
