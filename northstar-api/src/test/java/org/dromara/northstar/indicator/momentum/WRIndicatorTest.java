package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.WilliamsRIndicator;

class WRIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jWilliamsR() {
		WRIndicator wr = new WRIndicator(Ta4jTestSupport.cfg("WR14", data.size() + 8), 14);
		Ta4jTestSupport.updateTree(wr, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		WilliamsRIndicator ta4jWr = new WilliamsRIndicator(series, 14);

		List<Double> actual = Ta4jTestSupport.values(wr);
		assertThat(actual).hasSize(data.size() - 13);
		for(int k = 0; k < actual.size(); k++) {
			int i = k + 13;
			assertThat(actual.get(k)).as("WR@%d", i).isCloseTo(ta4jWr.getValue(i).doubleValue(), offset(1e-8));
		}
	}
}
