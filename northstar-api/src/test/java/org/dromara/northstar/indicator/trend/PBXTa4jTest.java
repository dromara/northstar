package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.EMAIndicator;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

/**
 * PBX瀑布线与ta4j对照：PBn = (EMA(n) + MA(2n) + MA(4n)) / 3，
 * EMA与MA均可由ta4j对应指标精确复现，自最长子窗口（4n）攒满后输出
 */
class PBXTa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(160, 42);

	@Test
	void shouldMatchTa4jComposition() {
		int[] periods = {4, 6, 9, 13, 18, 24};
		PBXIndicator pbx = new PBXIndicator(Ta4jTestSupport.cfg("PBX", data.size() + 8), 4, 6, 9, 13, 18, 24);
		List<Indicator> lines = List.of(pbx.get(PBXIndicator.PB1), pbx.get(PBXIndicator.PB2), pbx.get(PBXIndicator.PB3), pbx.get(PBXIndicator.PB4), pbx.get(PBXIndicator.PB5), pbx.get(PBXIndicator.PB6));
		Ta4jTestSupport.updateTree(lines, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);
		for(int idx = 0; idx < periods.length; idx++) {
			int p = periods[idx];
			EMAIndicator ta4jEma = new EMAIndicator(close, p);
			SMAIndicator ta4jMa1 = new SMAIndicator(close, p * 2);
			SMAIndicator ta4jMa2 = new SMAIndicator(close, p * 4);
			List<Double> actual = Ta4jTestSupport.values(lines.get(idx));
			assertThat(actual).as("PB%d序列长度", idx + 1).hasSize(data.size() - (4 * p - 1));
			for(int k = 0; k < actual.size(); k++) {
				int i = k + 4 * p - 1;
				double expected = (ta4jEma.getValue(i).doubleValue() + ta4jMa1.getValue(i).doubleValue()
						+ ta4jMa2.getValue(i).doubleValue()) / 3;
				assertThat(actual.get(k)).as("PB%d@%d", idx + 1, i).isCloseTo(expected, offset(1e-8));
			}
		}
	}
}
