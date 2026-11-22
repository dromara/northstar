package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.dromara.northstar.indicator.model.Configuration;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.ParabolicSarIndicator;

class SARIndicatorTest {

	/**
	 * 手工推算的单调上涨行情：逐根验证SAR状态机与KLineCharts口径一致
	 * 每根K线 high = 110+i, low = 100+i
	 */
	@Test
	void shouldMatchHandCalculatedValuesOnMonotoneUpTrend() {
		Contract c = Ta4jTestSupport.CONTRACT;
		SARIndicator sar = new SARIndicator(Configuration.builder().indicatorName("SAR").contract(c).interval(Interval.M1)
				.cacheLength(20).lineStyle(LineStyle.DOTS).placement(IndicatorPlacement.MAIN).build(), 0.02, 0.02, 0.2);
		List<Ta4jTestSupport.Ohlcv> data = new java.util.ArrayList<>();
		for(int i = 0; i < 12; i++) {
			data.add(new Ta4jTestSupport.Ohlcv(105 + i, 110 + i, 100 + i, 108 + i, 100));
		}
		Ta4jTestSupport.updateTree(sar, Ta4jTestSupport.toBars(data));

		List<Double> actual = Ta4jTestSupport.values(sar);
		assertThat(actual).hasSize(12);
		// i0: 初始假定下跌趋势，sar 首算后被最高价击穿，翻转取极值 ep = low0 = 100
		assertThat(actual.get(0)).isCloseTo(100, offset(1e-9));
		// i1: sar=100.22 但不得高于近两根K线最低价 lowMin=100，收敛为100
		assertThat(actual.get(1)).isCloseTo(100, offset(1e-9));
		assertThat(actual.get(2)).isCloseTo(100.48, offset(1e-9));
		assertThat(actual.get(3)).isCloseTo(101.2312, offset(1e-9));
	}

	/**
	 * 与ta4j抛物线SAR对照：两者暖机口径不同（ta4j按Wilder原始定义，KLineCharts变体首根假定下跌），
	 * 长期都应贴合价格运行，仅做趋势贴合度校验
	 */
	@Test
	void shouldStayCloseToTa4jParabolicSar() {
		List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(300, 7);
		Contract c = Ta4jTestSupport.CONTRACT;
		SARIndicator sar = new SARIndicator(Configuration.builder().indicatorName("SAR").contract(c).interval(Interval.M1)
				.cacheLength(320).lineStyle(LineStyle.DOTS).placement(IndicatorPlacement.MAIN).build(), 0.02, 0.02, 0.2);
		Ta4jTestSupport.updateTree(sar, Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		ParabolicSarIndicator ta4jSar = new ParabolicSarIndicator(series);

		List<Double> actual = Ta4jTestSupport.values(sar);
		double mine = actual.getLast();
		double reference = ta4jSar.getValue(series.getBarCount() - 1).doubleValue();
		assertThat(mine).isCloseTo(reference, offset(Math.abs(reference) * 0.05));
	}
}
