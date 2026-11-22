package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

/**
 * RSI指标与ta4j RSIIndicator对照：两者都是Wilder平滑的涨跌幅比值（SMA(X,N,1)即MMA），
 * 仅平滑种子口径不同（本实现以首个涨跌幅播种，ta4j以0播种），差异随周期指数衰减，
 * 长序列末端应收敛一致
 */
class RSITa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(320, 42);

	@Test
	void shouldConvergeWithTa4jRsi() {
		RSIIndicator rsi = new RSIIndicator(Ta4jTestSupport.cfg("RSI14", data.size() + 8), 14);
		Ta4jTestSupport.updateTree(rsi, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		org.ta4j.core.indicators.RSIIndicator ta4jRsi = new org.ta4j.core.indicators.RSIIndicator(
				new ClosePriceIndicator(series), 14);

		List<Double> actual = Ta4jTestSupport.values(rsi);
		int size = data.size();
		// 自第200期起对照，平滑差异已收敛
		for(int i = 200; i < size; i++) {
			int k = i - (size - actual.size());
			assertThat(actual.get(k)).as("RSI@%d", i).isCloseTo(ta4jRsi.getValue(i).doubleValue(), offset(1e-3));
		}
	}
}
