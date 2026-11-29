package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

class MTMIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jCloseDifference() {
		MTMIndicator mtmInd = new MTMIndicator(Ta4jTestSupport.cfg("MTM", data.size() + 8), 12, 6);
		Ta4jTestSupport.updateTree(mtmInd.lines(), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);

		List<Double> mtm = Ta4jTestSupport.values(mtmInd.get(MTMIndicator.MTM));
		assertThat(mtm).hasSize(data.size() - 12);
		for(int k = 0; k < mtm.size(); k++) {
			int i = k + 12;
			double expected = close.getValue(i).doubleValue() - close.getValue(i - 12).doubleValue();
			assertThat(mtm.get(k)).as("MTM@%d", i).isCloseTo(expected, offset(1e-8));
		}

		// MAMTM为MTM的6周期均值
		List<Double> maMtm = Ta4jTestSupport.values(mtmInd.get(MTMIndicator.MAMTM));
		assertThat(maMtm).hasSize(mtm.size() - 5);
		for(int k = 0; k < maMtm.size(); k++) {
			int i = k + 12 + 5;
			double sum = 0;
			for(int j = i - 5; j <= i; j++) {
				sum += close.getValue(j).doubleValue() - close.getValue(j - 12).doubleValue();
			}
			assertThat(maMtm.get(k)).as("MAMTM@%d", i).isCloseTo(sum / 6, offset(1e-8));
		}
	}
}
