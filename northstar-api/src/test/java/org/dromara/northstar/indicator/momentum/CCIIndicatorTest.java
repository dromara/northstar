package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;

class CCIIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jCci() {
		CCIIndicator cci = new CCIIndicator(Ta4jTestSupport.cfg("CCI20", data.size() + 8), 20);
		Ta4jTestSupport.updateTree(cci, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		org.ta4j.core.indicators.CCIIndicator ta4jCci = new org.ta4j.core.indicators.CCIIndicator(series, 20);

		List<Double> actual = Ta4jTestSupport.values(cci);
		assertThat(actual).hasSize(data.size() - 19);
		for(int k = 0; k < actual.size(); k++) {
			int i = k + 19;
			assertThat(actual.get(k)).as("CCI@%d", i).isCloseTo(ta4jCci.getValue(i).doubleValue(), offset(1e-8));
		}
	}
}
