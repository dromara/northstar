package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

/**
 * MA指标与ta4j SMAIndicator对照：两者在窗口未满时都按可用样本数取均值，应全序列一致
 */
class MATa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jSma() {
		Indicator ma = new MAIndicator(Ta4jTestSupport.cfg("MA5", data.size() + 8), 5);
		Ta4jTestSupport.updateTree(ma, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		SMAIndicator ta4jSma = new SMAIndicator(new ClosePriceIndicator(series), 5);

		List<Double> actual = Ta4jTestSupport.values(ma);
		assertThat(actual).hasSize(data.size());
		for(int i = 0; i < actual.size(); i++) {
			assertThat(actual.get(i)).as("MA@%d", i).isCloseTo(ta4jSma.getValue(i).doubleValue(), offset(1e-8));
		}
	}
}
