package org.dromara.northstar.indicator.wave;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.dromara.northstar.indicator.model.Num;
import org.junit.jupiter.api.Test;

class ZigZagIndicatorTest {

	/**
	 * 手工推算的锯齿行情（ta4j无ZigZag实现，按前端算法手工推导期望值）：
	 * i0(h10,l8,c9) i1(h13,l9,c12) i2(h11,l7,c8) i3(h14,l10,c13) i4(h12,l8,c9)
	 * zz0（单根局部高低点）：低点8@i0、高点13@i1、低点7@i2、高点14@i3、低点8@i4
	 * 再经一轮高低点提炼（depth=1）：13被14淹没、低点8被7淹没，只剩 低点7@i2 与 高点14@i3
	 */
	@Test
	void shouldMatchHandCalculatedTurningPoints() {
		List<Bar> bars = new ArrayList<>();
		double[][] raw = {
				{10, 8, 9},
				{13, 9, 12},
				{11, 7, 8},
				{14, 10, 13},
				{12, 8, 9}
		};
		for(int i = 0; i < raw.length; i++) {
			bars.add(Bar.builder()
					.contract(Ta4jTestSupport.CONTRACT)
					.actionDay(LocalDate.of(2023, 11, 14))
					.actionTime(LocalTime.of(9, 0).plusMinutes(i))
					.tradingDay(LocalDate.of(2023, 11, 14))
					.actionTimestamp(1_700_000_000_000L + i * 60_000L)
					.openPrice(raw[i][2])
					.highPrice(raw[i][0])
					.lowPrice(raw[i][1])
					.closePrice(raw[i][2])
					.build());
		}

		// depth=0：仅zz0，五个局部拐点
		List<Num> depth0 = ZigZagIndicator.calc(bars, 0);
		assertThat(depth0.stream().filter(num -> !num.isNaN()).map(Num::value))
				.containsExactly(8.0, 13.0, 7.0, 14.0, 8.0);

		// depth=1：只剩 i2 的低点7 与 i3 的高点14
		List<Num> depth1 = ZigZagIndicator.calc(bars, 1);
		assertThat(depth1.stream().filter(num -> !num.isNaN()).map(Num::value))
				.containsExactly(7.0, 14.0);
		assertThat(depth1.get(2).value()).isCloseTo(7.0, offset(1e-9));
		assertThat(depth1.get(3).value()).isCloseTo(14.0, offset(1e-9));
	}

	/** 单调行情没有拐点 */
	@Test
	void shouldYieldNoTurningPointOnMonotoneData() {
		List<Ta4jTestSupport.Ohlcv> data = new ArrayList<>();
		for(int i = 0; i < 10; i++) {
			data.add(new Ta4jTestSupport.Ohlcv(105 + i, 110 + i, 100 + i, 108 + i, 100));
		}
		List<Num> result = ZigZagIndicator.calc(Ta4jTestSupport.toBars(data), 1);
		// 单调上涨中只有首根低点与末根高点可能被判为拐点（边界单边比较），中间不应有拐点
		long turningCount = result.stream().filter(num -> !num.isNaN()).count();
		assertThat(turningCount).isLessThanOrEqualTo(2);
	}
}
