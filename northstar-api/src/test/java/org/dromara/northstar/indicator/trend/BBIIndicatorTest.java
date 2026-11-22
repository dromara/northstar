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

class BBIIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jSmaComposition() {
		BBIIndicator bbi = new BBIIndicator(Ta4jTestSupport.cfg("BBI", data.size() + 8), 3, 6, 12, 24);
		Ta4jTestSupport.updateTree(bbi, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);
		SMAIndicator ma3 = new SMAIndicator(close, 3);
		SMAIndicator ma6 = new SMAIndicator(close, 6);
		SMAIndicator ma12 = new SMAIndicator(close, 12);
		SMAIndicator ma24 = new SMAIndicator(close, 24);

		List<Double> actual = Ta4jTestSupport.values(bbi);
		// 最长周期24攒满后才开始输出
		assertThat(actual).hasSize(data.size() - 23);
		for(int k = 0; k < actual.size(); k++) {
			int i = k + 23;
			double expected = (ma3.getValue(i).doubleValue() + ma6.getValue(i).doubleValue()
					+ ma12.getValue(i).doubleValue() + ma24.getValue(i).doubleValue()) / 4;
			assertThat(actual.get(k)).as("BBI@%d", i).isCloseTo(expected, offset(1e-8));
		}
	}
}
