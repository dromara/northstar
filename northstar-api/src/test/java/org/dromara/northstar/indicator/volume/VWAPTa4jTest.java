package org.dromara.northstar.indicator.volume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;

/**
 * VWAP指标对照：ta4j的VWAP使用典型价（H+L+C)/3，本实现使用收盘价，口径不同，
 * 因此用ta4j序列数据按本实现定义（窗口内收盘价按成交量加权）构造参照值
 */
class VWAPTa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchReferenceFromTa4jSeries() {
		int barCount = 30;
		VWAPIndicator vwap = new VWAPIndicator(Ta4jTestSupport.cfg("VWAP", data.size() + 8), barCount);
		Ta4jTestSupport.updateTree(vwap, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);

		List<Double> actual = Ta4jTestSupport.values(vwap);
		assertThat(actual).hasSize(data.size() - barCount + 1);
		for(int k = 0; k < actual.size(); k++) {
			int i = k + barCount - 1;
			double sum = 0;
			double accVol = 0;
			for(int j = i - barCount + 1; j <= i; j++) {
				double vol = series.getBar(j).getVolume().doubleValue();
				sum += series.getBar(j).getClosePrice().doubleValue() * vol;
				accVol += vol;
			}
			assertThat(actual.get(k)).as("VWAP@%d", i).isCloseTo(sum / accVol, offset(1e-8));
		}
	}
}
