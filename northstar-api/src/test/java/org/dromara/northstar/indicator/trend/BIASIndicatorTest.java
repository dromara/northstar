package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

class BIASIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jSmaComposition() {
		BIASIndicator bias = new BIASIndicator(Ta4jTestSupport.cfg("BIAS6", data.size() + 8), 6);
		Ta4jTestSupport.updateTree(bias, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);
		SMAIndicator ma6 = new SMAIndicator(close, 6);

		List<Double> actual = Ta4jTestSupport.values(bias);
		assertThat(actual).hasSize(data.size() - 5);
		for(int k = 0; k < actual.size(); k++) {
			int i = k + 5;
			double ma = ma6.getValue(i).doubleValue();
			double expected = (close.getValue(i).doubleValue() - ma) / ma * 100;
			assertThat(actual.get(k)).as("BIAS@%d", i).isCloseTo(expected, offset(1e-8));
		}
	}
}
