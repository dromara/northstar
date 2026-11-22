package org.dromara.northstar.indicator.volume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;

class SettlePriceIndicatorTest {

	/**
	 * 手工推算：跨两个交易日
	 * 第1日：bar0(c100,h110,l90,v100)，bar1(c120,h130,l110,v300)
	 *   sp0 = (2*100+110+90)/4 = 100
	 *   sp1 = 0.75 * (2*120+130+110)/4 + 0.25 * 100 = 0.75*120 + 25 = 115
	 * 第2日：bar2(c200,h210,l190,v200)，换日重置
	 *   sp2 = (2*200+210+190)/4 = 200
	 */
	@Test
	void shouldMatchHandCalculatedValuesAcrossTradingDays() {
		SettlePriceIndicator sp = new SettlePriceIndicator(Ta4jTestSupport.CONTRACT, Interval.M1);
		List<Bar> bars = List.of(
				bar(LocalDate.of(2023, 11, 14), 0, 100, 110, 90, 100),
				bar(LocalDate.of(2023, 11, 14), 1, 120, 130, 110, 300),
				bar(LocalDate.of(2023, 11, 15), 2, 200, 210, 190, 200));
		Ta4jTestSupport.updateTree(sp, bars);

		List<Double> actual = Ta4jTestSupport.values(sp);
		assertThat(actual).hasSize(3);
		assertThat(actual.get(0)).isCloseTo(100, offset(1e-9));
		assertThat(actual.get(1)).isCloseTo(115, offset(1e-9));
		assertThat(actual.get(2)).isCloseTo(200, offset(1e-9));
	}

	private Bar bar(LocalDate tradingDay, int minute, double close, double high, double low, double volume) {
		return Bar.builder()
				.contract(Ta4jTestSupport.CONTRACT)
				.actionDay(tradingDay)
				.actionTime(LocalTime.of(9, 0).plusMinutes(minute))
				.tradingDay(tradingDay)
				.actionTimestamp(1_700_000_000_000L + minute * 60_000L)
				.openPrice(close)
				.highPrice(high)
				.lowPrice(low)
				.closePrice(close)
				.volumeDelta(volume)
				.build();
	}
}
