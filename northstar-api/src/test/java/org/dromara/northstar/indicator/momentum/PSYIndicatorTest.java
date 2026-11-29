package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

class PSYIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	/** ta4j没有PSY指标，用ta4j序列数据按定义（N日内上涨天数占比）构造参照值 */
	@Test
	void shouldMatchReferenceFromTa4jSeries() {
		PSYIndicator psyInd = new PSYIndicator(Ta4jTestSupport.cfg("PSY", data.size() + 8), 12, 6);
		Ta4jTestSupport.updateTree(psyInd.lines(), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);

		List<Double> psy = Ta4jTestSupport.values(psyInd.get(PSYIndicator.PSY));
		assertThat(psy).hasSize(data.size() - 11);
		for(int k = 0; k < psy.size(); k++) {
			int i = k + 11;
			int upCount = 0;
			for(int j = i - 11; j <= i; j++) {
				double prev = close.getValue(Math.max(0, j - 1)).doubleValue();
				if(close.getValue(j).doubleValue() > prev && j > 0) {
					upCount++;
				}
			}
			assertThat(psy.get(k)).as("PSY@%d", i).isCloseTo(upCount / 12.0 * 100, offset(1e-8));
		}

		// MAPSY为PSY的6周期均值
		List<Double> maPsy = Ta4jTestSupport.values(psyInd.get(PSYIndicator.MAPSY));
		assertThat(maPsy).hasSize(psy.size() - 5);
		for(int k = 0; k < maPsy.size(); k++) {
			double sum = 0;
			for(int j = k; j <= k + 5; j++) {
				sum += psy.get(j);
			}
			assertThat(maPsy.get(k)).as("MAPSY@%d", k + 16).isCloseTo(sum / 6, offset(1e-8));
		}
	}
}
