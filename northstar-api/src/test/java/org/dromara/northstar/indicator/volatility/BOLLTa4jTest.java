package org.dromara.northstar.indicator.volatility;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.averages.SMAIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsLowerIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsMiddleIndicator;
import org.ta4j.core.indicators.bollinger.BollingerBandsUpperIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import org.ta4j.core.indicators.statistics.StandardDeviationIndicator;

/**
 * BOLL指标与ta4j布林带对照：中轨为20周期SMA，上下轨为中轨±2倍标准差
 */
class BOLLTa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jBollingerBands() {
		BOLLIndicator boll = new BOLLIndicator(Ta4jTestSupport.cfg("BOLL", data.size() + 8), 20, 2);
		Ta4jTestSupport.updateTree(List.of(boll.get(BOLLIndicator.MID), boll.get(BOLLIndicator.UPPER), boll.get(BOLLIndicator.LOWER)), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ClosePriceIndicator close = new ClosePriceIndicator(series);
		BollingerBandsMiddleIndicator ta4jMid = new BollingerBandsMiddleIndicator(new SMAIndicator(close, 20));
		StandardDeviationIndicator ta4jStd = new StandardDeviationIndicator(close, 20);
		BollingerBandsUpperIndicator ta4jUpper = new BollingerBandsUpperIndicator(ta4jMid, ta4jStd,
				org.ta4j.core.num.DecimalNum.valueOf(2));
		BollingerBandsLowerIndicator ta4jLower = new BollingerBandsLowerIndicator(ta4jMid, ta4jStd,
				org.ta4j.core.num.DecimalNum.valueOf(2));

		List<Double> mid = Ta4jTestSupport.values(boll.get(BOLLIndicator.MID));
		List<Double> upper = Ta4jTestSupport.values(boll.get(BOLLIndicator.UPPER));
		List<Double> lower = Ta4jTestSupport.values(boll.get(BOLLIndicator.LOWER));
		int size = data.size();
		// 上下轨自20周期标准差攒满后输出，统一对照序列末端
		for(int k = 0; k < upper.size(); k++) {
			int i = size - upper.size() + k;
			assertThat(upper.get(k)).as("UPPER@%d", i).isCloseTo(ta4jUpper.getValue(i).doubleValue(), offset(1e-8));
			assertThat(lower.get(k)).as("LOWER@%d", i).isCloseTo(ta4jLower.getValue(i).doubleValue(), offset(1e-8));
		}
		for(int k = 0; k < mid.size(); k++) {
			int i = size - mid.size() + k;
			assertThat(mid.get(k)).as("MID@%d", i).isCloseTo(ta4jMid.getValue(i).doubleValue(), offset(1e-8));
		}
	}
}
