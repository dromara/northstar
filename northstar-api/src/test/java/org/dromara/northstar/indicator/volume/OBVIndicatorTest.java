package org.dromara.northstar.indicator.volume;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.volume.OnBalanceVolumeIndicator;

class OBVIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(120, 42);

	@Test
	void shouldMatchTa4jObv() {
		OBVIndicator obvInd = new OBVIndicator(Ta4jTestSupport.cfg("OBV", data.size() + 8), 30);
		Ta4jTestSupport.updateTree(obvInd.lines(), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		OnBalanceVolumeIndicator ta4jObv = new OnBalanceVolumeIndicator(series);

		List<Double> obv = Ta4jTestSupport.values(obvInd.get(OBVIndicator.OBV));
		assertThat(obv).hasSize(data.size());
		// 首期累加口径可能不同（是否计入首根成交量），以首期差值对齐后全序列应一致
		double shift = ta4jObv.getValue(0).doubleValue() - obv.get(0);
		for(int i = 0; i < obv.size(); i++) {
			assertThat(obv.get(i) + shift).as("OBV@%d", i)
					.isCloseTo(ta4jObv.getValue(i).doubleValue(), offset(1e-8));
		}

		// MAOBV为OBV的30周期均值，自第29期输出
		List<Double> maObv = Ta4jTestSupport.values(obvInd.get(OBVIndicator.MAOBV));
		assertThat(maObv).hasSize(data.size() - 29);
		for(int k = 0; k < maObv.size(); k++) {
			int i = k + 29;
			double sum = 0;
			for(int j = i - 29; j <= i; j++) {
				sum += ta4jObv.getValue(j).doubleValue();
			}
			assertThat(maObv.get(k) + shift).as("MAOBV@%d", i).isCloseTo(sum / 30, offset(1e-8));
		}
	}
}
