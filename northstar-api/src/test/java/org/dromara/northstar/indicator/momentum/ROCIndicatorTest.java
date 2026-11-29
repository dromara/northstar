package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

class ROCIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jRoc() {
		ROCIndicator rocInd = new ROCIndicator(Ta4jTestSupport.cfg("ROC", data.size() + 8), 12, 6);
		Ta4jTestSupport.updateTree(rocInd.lines(), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);
		org.ta4j.core.indicators.ROCIndicator ta4jRoc = new org.ta4j.core.indicators.ROCIndicator(close, 12);

		List<Double> roc = Ta4jTestSupport.values(rocInd.get(ROCIndicator.ROC));
		// ta4j与KLineCharts在历史不足12周期时退化为与首期收盘价比较，自第11期起输出
		assertThat(roc).hasSize(data.size() - 11);
		for(int k = 0; k < roc.size(); k++) {
			int i = k + 11;
			assertThat(roc.get(k)).as("ROC@%d", i).isCloseTo(ta4jRoc.getValue(i).doubleValue(), offset(1e-8));
		}

		// MAROC为ROC的6周期均值
		List<Double> maRoc = Ta4jTestSupport.values(rocInd.get(ROCIndicator.MAROC));
		assertThat(maRoc).hasSize(roc.size() - 5);
		for(int k = 0; k < maRoc.size(); k++) {
			int i = k + 11 + 5;
			double sum = 0;
			for(int j = i - 5; j <= i; j++) {
				sum += ta4jRoc.getValue(j).doubleValue();
			}
			assertThat(maRoc.get(k)).as("MAROC@%d", i).isCloseTo(sum / 6, offset(1e-8));
		}
	}
}
