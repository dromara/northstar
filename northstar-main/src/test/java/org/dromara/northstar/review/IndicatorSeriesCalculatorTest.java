package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.IndicatorMetadata;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.IndicatorVO;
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
					.openInterest(8000)
					.build());
		}
		return bars;
	}

	@Test
	void shouldCalculateMaSeries() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(60),
				List.of(new IndicatorSpec("MA", Map.of("period", 5))));
		assertThat(result).hasSize(1);
		IndicatorVO ma = result.getFirst();
		IndicatorMetadata meta = ma.metadata();
		assertThat(meta.getName()).isEqualTo("MA5");
		assertThat(meta.getGroup()).isEqualTo("MA5");
		assertThat(meta.getSpecType()).isEqualTo("MA");
		assertThat(meta.getPlacement()).isEqualTo(IndicatorPlacement.MAIN);
		assertThat(meta.getStyle()).isEqualTo(LineStyle.LINES);
		assertThat(ma.data()).isNotEmpty();
		// 均线值应接近最近5根收盘价的均值
		List<Bar> bars = bars(60);
		double expected = bars.subList(55, 60).stream().mapToDouble(Bar::closePrice).average().orElse(0);
		assertThat(ma.data().getLast().getValue()).isCloseTo(expected,
				org.assertj.core.data.Offset.offset(0.01));
		// 数值序列时间戳与K线对齐
		assertThat(ma.data().getLast().getTimestamp()).isEqualTo(bars.getLast().actionTimestamp());
	}

	@Test
	void shouldCalculateMacdMultiLines() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(60),
				List.of(new IndicatorSpec("MACD", Map.of("short", 12, "long", 26, "signal", 9))));
		assertThat(result).hasSize(3);
		assertThat(result).allSatisfy(vo -> {
			assertThat(vo.metadata().getGroup()).isEqualTo("MACD");
			assertThat(vo.metadata().getSpecType()).isEqualTo("MACD");
			assertThat(vo.metadata().getPlacement()).isEqualTo(IndicatorPlacement.SUB);
		});
		assertThat(result.stream().map(vo -> vo.metadata().getName())).containsExactly("DIFF", "DEA", "MACD");
		// MACD 柱线按柱状渲染
		assertThat(result.get(2).metadata().getStyle()).isEqualTo(LineStyle.ZERO_BASED_BARS);
	}

	@Test
	void shouldMapVolAndOiFromBarFields() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(30),
				List.of(new IndicatorSpec("VOL", Map.of()), new IndicatorSpec("OI", Map.of())));
		assertThat(result).hasSize(2);
		IndicatorVO vol = result.getFirst();
		assertThat(vol.metadata().getPlacement()).isEqualTo(IndicatorPlacement.SUB);
		assertThat(vol.metadata().getStyle()).isEqualTo(LineStyle.BARS);
		assertThat(vol.data()).hasSize(30);
		assertThat(vol.data().getLast().getValue()).isEqualTo(1000);
		assertThat(result.get(1).data().getLast().getValue()).isEqualTo(8000);
	}

	@Test
	void shouldSkipUnsupportedTypeAndNullSpecs() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(30),
				List.of(new IndicatorSpec("UNKNOWN_TYPE", Map.of())));
		assertThat(result).isEmpty();
		assertThat(calculator.calculate(CONTRACT, Interval.M1, bars(30), null)).isEmpty();
		assertThat(calculator.calculate(CONTRACT, Interval.M1, List.of(),
				List.of(new IndicatorSpec("MA", Map.of())))).isEmpty();
	}
}
