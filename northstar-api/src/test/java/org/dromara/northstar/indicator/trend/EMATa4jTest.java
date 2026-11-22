package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.EMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

/**
 * EMA指标与ta4j EMAIndicator对照：两者都以首值为种子做 2/(N+1) 递推，应全序列一致
 */
class EMATa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jEma() {
		Indicator ema = new org.dromara.northstar.indicator.trend.EMAIndicator(
				Ta4jTestSupport.cfg("EMA12", data.size() + 8), 12);
		Ta4jTestSupport.updateTree(ema, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		EMAIndicator ta4jEma = new EMAIndicator(new ClosePriceIndicator(series), 12);

		List<Double> actual = Ta4jTestSupport.values(ema);
		assertThat(actual).hasSize(data.size());
		for(int i = 0; i < actual.size(); i++) {
			assertThat(actual.get(i)).as("EMA@%d", i).isCloseTo(ta4jEma.getValue(i).doubleValue(), offset(1e-8));
		}
	}
}
