package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.indicator.Ta4jTestSupport;
import org.junit.jupiter.api.Test;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.adx.ADXIndicator;
import org.ta4j.core.indicators.adx.MinusDIIndicator;
import org.ta4j.core.indicators.adx.PlusDIIndicator;

class DMIIndicatorTest {

	private final List<Ta4jTestSupport.Ohlcv> data = Ta4jTestSupport.randomWalk(320, 42);

	/**
	 * 与ta4j动向指标对照：两者均为Wilder平滑，仅平滑初值口径不同（本实现以首个完整窗口累加和播种，
	 * 与KLineCharts一致；ta4j以首值起推），差异随周期数指数衰减，长序列末端应收敛一致
	 */
	@Test
	void shouldConvergeWithTa4jAdxFamily() {
		DMIIndicator dmi = new DMIIndicator(Ta4jTestSupport.cfg("DMI", data.size() + 8), 14, 6);
		Ta4jTestSupport.updateTree(List.of(dmi.get(DMIIndicator.PDI), dmi.get(DMIIndicator.MDI), dmi.get(DMIIndicator.ADX), dmi.get(DMIIndicator.ADXR)),
				Ta4jTestSupport.toBars(data));

		BarSeries series = Ta4jTestSupport.toTa4jSeries(data);
		PlusDIIndicator ta4jPdi = new PlusDIIndicator(series, 14);
		MinusDIIndicator ta4jMdi = new MinusDIIndicator(series, 14);
		ADXIndicator ta4jAdx = new ADXIndicator(series, 14, 14);
		int last = series.getBarCount() - 1;

		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.PDI)).getLast()).as("PDI")
				.isCloseTo(ta4jPdi.getValue(last).doubleValue(), offset(1e-4));
		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.MDI)).getLast()).as("MDI")
				.isCloseTo(ta4jMdi.getValue(last).doubleValue(), offset(1e-4));
		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.ADX)).getLast()).as("ADX")
				.isCloseTo(ta4jAdx.getValue(last).doubleValue(), offset(1e-4));
	}

	/** 输出窗口校验：PDI/MDI自第13期输出，ADX自第26期输出，ADXR再晚5期 */
	@Test
	void shouldEmitLinesAfterWarmup() {
		List<Ta4jTestSupport.Ohlcv> sample = Ta4jTestSupport.randomWalk(60, 7);
		DMIIndicator dmi = new DMIIndicator(Ta4jTestSupport.cfg("DMI", sample.size() + 8), 14, 6);
		Ta4jTestSupport.updateTree(List.of(dmi.get(DMIIndicator.PDI), dmi.get(DMIIndicator.MDI), dmi.get(DMIIndicator.ADX), dmi.get(DMIIndicator.ADXR)),
				Ta4jTestSupport.toBars(sample));

		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.PDI))).hasSize(60 - 13);
		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.MDI))).hasSize(60 - 13);
		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.ADX))).hasSize(60 - 26);
		assertThat(Ta4jTestSupport.values(dmi.get(DMIIndicator.ADXR))).hasSize(60 - 26 - 5);
	}
}
