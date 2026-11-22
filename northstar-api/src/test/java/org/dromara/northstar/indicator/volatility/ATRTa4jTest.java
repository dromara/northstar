package org.dromara.northstar.indicator.volatility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.helpers.TRIndicator;

/**
 * ATR指标与ta4j对照：本实现ATR为TR的N周期简单平均（注意ta4j ATRIndicator是Wilder平滑，口径不同），
 * 因此参照值用ta4j TRIndicator + SMAIndicator组合构造。
 * TR内部就绪门槛为16期，ATR序列自 16+N-1 期起与参照完全一致
 */
class ATRTa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jTrSmaComposition() {
		ATRIndicator atr = new ATRIndicator(Ta4jTestSupport.CONTRACT, Interval.M1, 14);
		Ta4jTestSupport.updateTree(atr, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		SMAIndicator ta4jAtr = new SMAIndicator(new TRIndicator(series), 14);

		List<Double> actual = Ta4jTestSupport.values(atr);
		int size = data.size();
		for(int k = 0; k < actual.size(); k++) {
			int i = size - actual.size() + k;
			// TR自第16期才输出，其14周期窗口自第29期起才与全量TR的均值一致
			if(i < 16 + 14 - 1) {
				continue;
			}
			assertThat(actual.get(k)).as("ATR@%d", i).isCloseTo(ta4jAtr.getValue(i).doubleValue(), offset(1e-8));
		}
	}
}
