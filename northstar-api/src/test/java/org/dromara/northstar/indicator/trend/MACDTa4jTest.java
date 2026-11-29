package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.MACDIndicator;
import org.ta4j.core.indicators.averages.EMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

/**
 * MACD指标与ta4j对照：DIFF对应ta4j MACDIndicator，DEA对应其9周期EMA，
 * MACD柱按国内惯例为 (DIFF-DEA)*2，由ta4j两线值换算
 */
class MACDTa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jMacdFamily() {
		org.dromara.northstar.indicator.trend.MACDIndicator macd =
				new org.dromara.northstar.indicator.trend.MACDIndicator(Ta4jTestSupport.CONTRACT, Interval.M1, 12, 26, 9);
		Indicator dif = macd.get(org.dromara.northstar.indicator.trend.MACDIndicator.DIF);
		Indicator dea = macd.get(org.dromara.northstar.indicator.trend.MACDIndicator.DEA);
		Ta4jTestSupport.updateTree(List.of(dif, dea, macd.get("MACD")), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		MACDIndicator ta4jMacd = new MACDIndicator(new ClosePriceIndicator(series), 12, 26);
		EMAIndicator ta4jDea = new EMAIndicator(ta4jMacd, 9);

		List<Double> diff = Ta4jTestSupport.values(dif);
		List<Double> deaVals = Ta4jTestSupport.values(dea);
		List<Double> bar = Ta4jTestSupport.values(macd.get("MACD"));
		// 便捷构造器的指标线缓存为16，对照最后16个点（EMA链种子相同，任意位置都应一致）
		int size = data.size();
		for(int k = 0; k < diff.size(); k++) {
			int i = size - diff.size() + k;
			assertThat(diff.get(k)).as("DIFF@%d", i).isCloseTo(ta4jMacd.getValue(i).doubleValue(), offset(1e-8));
			assertThat(deaVals.get(k)).as("DEA@%d", i).isCloseTo(ta4jDea.getValue(i).doubleValue(), offset(1e-8));
			double expectedBar = (ta4jMacd.getValue(i).doubleValue() - ta4jDea.getValue(i).doubleValue()) * 2;
			assertThat(bar.get(k)).as("MACD@%d", i).isCloseTo(expectedBar, offset(1e-8));
		}
	}
}
