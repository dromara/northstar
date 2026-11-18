package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.SnapshotIndicator;
import org.junit.jupiter.api.Test;

class IndicatorSeriesCalculatorTest {

	private final IndicatorSeriesCalculator calculator = new IndicatorSeriesCalculator();

	private static final Contract CONTRACT = Contract.builder()
			.contractId("rb2505@SHFE@FUTURES")
			.unifiedSymbol("rb2505@SHFE@FUTURES")
			.symbol("rb2505")
			.build();

	private static List<Bar> bars(int count) {
		List<Bar> bars = new ArrayList<>();
		long base = 1_700_000_000_000L;
		for(int i = 0; i < count; i++) {
			double price = 3500 + i * 2;
			bars.add(Bar.builder()
					.contract(CONTRACT)
					.actionDay(LocalDate.of(2023, 11, 14))
					.actionTime(LocalTime.of(10, 0).plusMinutes(i))
					.tradingDay(LocalDate.of(2023, 11, 14))
					.actionTimestamp(base + i * 60_000L)
					.openPrice(price)
					.highPrice(price + 6)
					.lowPrice(price - 6)
					.closePrice(price + 2)
					.volumeDelta(1000)
					.build());
		}
		return bars;
	}

	@Test
	void shouldCalculateMaSeries() {
		List<SnapshotIndicator> result = calculator.calculate(CONTRACT, Interval.M1, bars(60),
				List.of(new IndicatorSpec("MA", Map.of("period", 5))));
		assertThat(result).hasSize(1);
		SnapshotIndicator ma = result.getFirst();
		assertThat(ma.name()).isEqualTo("MA5");
		assertThat(ma.series()).isNotEmpty();
		assertThat(ma.series().getLast().values()).containsKey("MA");
		// 均线值应接近最近5根收盘价的均值
		List<Bar> bars = bars(60);
		double expected = bars.subList(55, 60).stream().mapToDouble(Bar::closePrice).average().orElse(0);
		assertThat(ma.series().getLast().values().get("MA")).isCloseTo(expected,
				org.assertj.core.data.Offset.offset(0.01));
	}

	@Test
	void shouldCalculateMacdMultiLines() {
		List<SnapshotIndicator> result = calculator.calculate(CONTRACT, Interval.M1, bars(60),
				List.of(new IndicatorSpec("MACD", Map.of("short", 12, "long", 26, "signal", 9))));
		assertThat(result).hasSize(1);
		Map<String, Double> lastValues = result.getFirst().series().getLast().values();
		assertThat(lastValues.keySet()).anyMatch(key -> key.toUpperCase().endsWith("DIFF"));
		assertThat(lastValues.keySet()).anyMatch(key -> key.toUpperCase().endsWith("DEA"));
	}

	@Test
	void shouldSkipUnsupportedTypeAndNullSpecs() {
		List<SnapshotIndicator> result = calculator.calculate(CONTRACT, Interval.M1, bars(30),
				List.of(new IndicatorSpec("UNKNOWN_TYPE", Map.of())));
		assertThat(result).isEmpty();
		assertThat(calculator.calculate(CONTRACT, Interval.M1, bars(30), null)).isEmpty();
		assertThat(calculator.calculate(CONTRACT, Interval.M1, List.of(),
				List.of(new IndicatorSpec("MA", Map.of())))).isEmpty();
	}
}
