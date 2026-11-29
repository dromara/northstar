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

class DMAIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jSmaComposition() {
		DMAIndicator dmaInd = new DMAIndicator(Ta4jTestSupport.cfg("DMA", data.size() + 8), 10, 50, 10);
		Ta4jTestSupport.updateTree(dmaInd.lines(), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);
		SMAIndicator ma10 = new SMAIndicator(close, 10);
		SMAIndicator ma50 = new SMAIndicator(close, 50);

		List<Double> dma = Ta4jTestSupport.values(dmaInd.get(DMAIndicator.DMA));
		assertThat(dma).hasSize(data.size() - 49);
		for(int k = 0; k < dma.size(); k++) {
			int i = k + 49;
			double expected = ma10.getValue(i).doubleValue() - ma50.getValue(i).doubleValue();
			assertThat(dma.get(k)).as("DMA@%d", i).isCloseTo(expected, offset(1e-8));
		}

		// AMA为DMA的10周期均值
		List<Double> ama = Ta4jTestSupport.values(dmaInd.get(DMAIndicator.AMA));
		assertThat(ama).hasSize(dma.size() - 9);
		for(int k = 0; k < ama.size(); k++) {
			int i = k + 49 + 9;
			double sum = 0;
			for(int j = i - 9; j <= i; j++) {
				sum += ma10.getValue(j).doubleValue() - ma50.getValue(j).doubleValue();
			}
			assertThat(ama.get(k)).as("AMA@%d", i).isCloseTo(sum / 10, offset(1e-8));
		}
	}
}
