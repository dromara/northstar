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

	@Test
	void shouldCalculateDmiMultiLines() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(80),
				List.of(new IndicatorSpec("DMI", Map.of("p1", 14, "p2", 6))));
		assertThat(result).hasSize(4);
		assertThat(result.stream().map(vo -> vo.metadata().getName())).containsExactly("PDI", "MDI", "ADX", "ADXR");
		assertThat(result).allSatisfy(vo -> {
			assertThat(vo.metadata().getGroup()).isEqualTo("DMI");
			assertThat(vo.metadata().getPlacement()).isEqualTo(IndicatorPlacement.SUB);
		});
		// 输入是单调上涨行情：MDI恒为0；PDI收敛于方向运动占比 2*100/12≈16.67；DX恒为100，ADX收敛于100
		assertThat(result.get(0).data().getLast().getValue()).isGreaterThan(16);
		assertThat(result.get(1).data()).allSatisfy(v -> assertThat(v.getValue()).isEqualTo(0));
		assertThat(result.get(2).data().getLast().getValue()).isGreaterThan(90);
	}

	@Test
	void shouldCalculateMainOverlayIndicators() {
		// PBX最长子窗口为 4*24=96 根K线，数据量需超过该暖机长度
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(120),
				List.of(new IndicatorSpec("BBI", Map.of("p1", 3, "p2", 6, "p3", 12, "p4", 24)),
						new IndicatorSpec("SAR", Map.of("p1", 2, "p2", 2, "p3", 20)),
						new IndicatorSpec("SP", Map.of()),
						new IndicatorSpec("PBX", Map.of())));
		assertThat(result).hasSize(9);	// BBI 1线 + SAR 1线 + SP 1线 + PBX 6线
		assertThat(result).allSatisfy(vo -> {
			assertThat(vo.metadata().getPlacement()).isEqualTo(IndicatorPlacement.MAIN);
			assertThat(vo.data()).isNotEmpty();
		});
		assertThat(result.get(1).metadata().getStyle()).isEqualTo(LineStyle.DOTS);	// SAR点状线
		assertThat(result.stream().map(vo -> vo.metadata().getName()))
				.containsExactly("BBI", "SAR", "SP", "PB1", "PB2", "PB3", "PB4", "PB5", "PB6");
	}

	@Test
	void shouldCalculateSubIndicators() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(80),
				List.of(new IndicatorSpec("WR", Map.of("p1", 6)),
						new IndicatorSpec("CCI", Map.of("p1", 20)),
						new IndicatorSpec("BIAS", Map.of("p1", 6)),
						new IndicatorSpec("MTM", Map.of("p1", 12, "p2", 6)),
						new IndicatorSpec("DMA", Map.of("p1", 10, "p2", 50, "p3", 10))));
		assertThat(result).hasSize(7);
		assertThat(result).allSatisfy(vo -> {
			assertThat(vo.metadata().getPlacement()).isEqualTo(IndicatorPlacement.SUB);
			assertThat(vo.data()).isNotEmpty();
		});
		assertThat(result.stream().map(vo -> vo.metadata().getName()))
				.containsExactly("WR6", "CCI20", "BIAS6", "MTM", "MAMTM", "DMA", "AMA");
	}

	@Test
	void shouldEmitNonEmptySeriesForClassicIndicators() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(120),
				List.of(new IndicatorSpec("RSI", Map.of("p1", 14)),
						new IndicatorSpec("KDJ", Map.of("p1", 9, "p2", 3, "p3", 3)),
						new IndicatorSpec("BOLL", Map.of("p1", 20, "p2", 2)),
						new IndicatorSpec("PBX", Map.of())));
		assertThat(result).hasSize(12);	// RSI 1线 + KDJ 2线 + BOLL 3线 + PBX 6线
		assertThat(result).allSatisfy(vo -> assertThat(vo.data()).as(vo.metadata().getName()).isNotEmpty());
	}

	@Test
	void shouldTrimWarmupPrefixWhenVisibleFromGiven() {
		List<Bar> allBars = bars(300);
		long cutoff = allBars.get(201).actionTimestamp();
		List<IndicatorSpec> specs = List.of(new IndicatorSpec("MACD", Map.of()));

		// 暖机前缀参与计算但不下发：首个输出点落在 cutoff（可见窗口首根）
		List<IndicatorVO> trimmed = calculator.calculate(CONTRACT, Interval.M1, allBars, specs, cutoff);
		// 全量序列作为参照
		List<IndicatorVO> full = calculator.calculate(CONTRACT, Interval.M1, allBars, specs);
		assertThat(trimmed).hasSize(3);
		for(int i = 0; i < 3; i++) {
			List<org.dromara.northstar.common.model.TimeSeriesValue> trimmedData = trimmed.get(i).data();
			assertThat(trimmedData).allSatisfy(v -> assertThat(v.getTimestamp()).isGreaterThanOrEqualTo(cutoff));
			assertThat(trimmedData.getFirst().getTimestamp()).isEqualTo(allBars.get(201).actionTimestamp());
			// 暖机收敛后，裁剪序列与同时间戳的全量序列完全一致（DIF不会在窗口首根归零）
			assertThat(trimmedData).containsExactlyElementsOf(full.get(i).data().subList(201, 300));
		}

		// 对照：不带暖机前缀直接从窗口首根播种时，DIF/DEA 恰好为0（复现归零假象）
		List<IndicatorVO> coldStart = calculator.calculate(CONTRACT, Interval.M1, allBars.subList(201, 300), specs);
		assertThat(coldStart.get(0).data().getFirst().getValue()).isEqualTo(0);
		assertThat(trimmed.get(0).data().getFirst().getValue()).isNotEqualTo(0);
	}

	@Test
	void shouldCalculateZigZagAsSparseSeries() {
		List<IndicatorVO> result = calculator.calculate(CONTRACT, Interval.M1, bars(30),
				List.of(new IndicatorSpec("ZIGZAG", Map.of("p1", 1))));
		assertThat(result).hasSize(1);
		IndicatorVO zz = result.getFirst();
		assertThat(zz.metadata().getPlacement()).isEqualTo(IndicatorPlacement.MAIN);
		// 单调行情最多只有首尾两个拐点，序列稀疏
		assertThat(zz.data().size()).isLessThanOrEqualTo(2);
	}
}
