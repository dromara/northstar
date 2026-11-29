package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.StochasticOscillatorKIndicator;
import org.ta4j.core.indicators.averages.WildersMAIndicator;

/**
 * KD指标与ta4j对照：K = Wilder平滑(RSV,M1)，D = Wilder平滑(K,M2)，RSV对应ta4j随机指标%K。
 * 两者平滑种子口径不同（本实现以首个RSV播种，ta4j以首个部分窗口值播种），
 * 差异随周期指数衰减，长序列末端应收敛一致
 */
class KDTa4jTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(200, 42);

	@Test
	void shouldConvergeWithTa4jStochastic() {
		KDIndicator kd = new KDIndicator(Ta4jTestSupport.CONTRACT, Interval.M1, 9, 3, 3);
		Ta4jTestSupport.updateTree(List.of(kd.get(KDIndicator.K), kd.get(KDIndicator.D)), Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		StochasticOscillatorKIndicator stochK = new StochasticOscillatorKIndicator(series, 9);
		WildersMAIndicator ta4jK = new WildersMAIndicator(stochK, 3);
		WildersMAIndicator ta4jD = new WildersMAIndicator(ta4jK, 3);

		List<Double> k = Ta4jTestSupport.values(kd.get(KDIndicator.K));
		List<Double> d = Ta4jTestSupport.values(kd.get(KDIndicator.D));
		int size = data.size();
		// 便捷构造器的指标线缓存为16，对照序列末端（平滑差异已收敛）
		for(int idx = 0; idx < k.size(); idx++) {
			int i = size - k.size() + idx;
			assertThat(k.get(idx)).as("K@%d", i).isCloseTo(ta4jK.getValue(i).doubleValue(), offset(1e-4));
			assertThat(d.get(idx)).as("D@%d", i).isCloseTo(ta4jD.getValue(i).doubleValue(), offset(1e-4));
		}
	}
}
