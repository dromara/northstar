package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.WildersMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

/**
 * SMA(X,N,1)指标与ta4j WildersMAIndicator对照：两者都是 1/N 递推的Wilder平滑，
 * 仅暖机口径不同（本实现以首值播种，ta4j以首值填充的模拟SMA播种），
 * 差异随周期指数衰减，长序列末端应收敛一致
 */
class SMATa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(320, 42);

	@Test
	void shouldConvergeWithTa4jWildersMa() {
		Indicator sma = new SMAIndicator(Ta4jTestSupport.cfg("SMA10", data.size() + 8), 10, 1);
		Ta4jTestSupport.updateTree(sma, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		WildersMAIndicator ta4jWilders = new WildersMAIndicator(new ClosePriceIndicator(series), 10);

		List<Double> actual = Ta4jTestSupport.values(sma);
		assertThat(actual).hasSize(data.size());
		// 自第250期起对照，暖机差异已收敛
		for(int i = 250; i < data.size(); i++) {
			assertThat(actual.get(i)).as("SMA@%d", i).isCloseTo(ta4jWilders.getValue(i).doubleValue(), offset(1e-5));
		}
	}
}
