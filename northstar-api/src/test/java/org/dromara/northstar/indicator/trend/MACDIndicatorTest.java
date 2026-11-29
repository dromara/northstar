package org.dromara.northstar.indicator.trend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.Indicator;
import org.junit.jupiter.api.Test;

class MACDIndicatorTest {
	
	Contract c = Contract.builder().build();

	@Test
	void testGrouping() {
		MACDIndicator macd = new MACDIndicator(c, Interval.M1, 12, 26, 9);
		// 本体与diff、dea线同属一个指标组，且绘制在副图
		assertThat(macd.get("MACD").getConfiguration().group()).isEqualTo("MACD");
		assertThat(macd.get("MACD").getConfiguration().placement()).isEqualTo(IndicatorPlacement.SUB);
		assertThat(macd.get("MACD").getConfiguration().lineStyle()).isEqualTo(LineStyle.ZERO_BASED_BARS);
		assertThat(macd.get(MACDIndicator.DIF).getConfiguration().group()).isEqualTo("MACD");
		assertThat(macd.get(MACDIndicator.DIF).getConfiguration().placement()).isEqualTo(IndicatorPlacement.SUB);
		assertThat(macd.get(MACDIndicator.DIF).getConfiguration().lineStyle()).isEqualTo(LineStyle.LINES);
		assertThat(macd.get(MACDIndicator.DEA).getConfiguration().group()).isEqualTo("MACD");
		assertThat(macd.get(MACDIndicator.DEA).getConfiguration().placement()).isEqualTo(IndicatorPlacement.SUB);
		assertThat(macd.get(MACDIndicator.DEA).getConfiguration().lineStyle()).isEqualTo(LineStyle.LINES);
		// 快慢线仅参与计算，不显示
		List<Indicator> fastSlowLines = macd.get(MACDIndicator.DIF).dependencies();
		assertThat(fastSlowLines).hasSize(2);
		assertThat(fastSlowLines).allMatch(line -> !line.getConfiguration().visible());
		assertThat(fastSlowLines).extracting(line -> line.getConfiguration().indicatorName())
				.containsExactlyInAnyOrder("MACD_fast", "MACD_slow");
	}
	
	@Test
	void testMultiIndicatorContract() {
		MACDIndicator macd = new MACDIndicator(c, Interval.M1, 12, 26, 9);
		// 多值指标契约：lines() 按图表展示顺序返回全部指标线，get(name) 按名取线且与 lines() 同实例
		assertThat(macd.get(MACDIndicator.DIF)).isSameAs(macd.lines().get(0));
		assertThat(macd.get(MACDIndicator.DEA)).isSameAs(macd.lines().get(1));
		assertThat(macd.get(MACDIndicator.MACD)).isSameAs(macd.lines().get(2));
		assertThat(macd.get(MACDIndicator.DIF).getConfiguration().indicatorName()).isEqualTo("DIFF");
		assertThat(macd.get(MACDIndicator.DEA).getConfiguration().indicatorName()).isEqualTo("DEA");
		assertThat(macd.get(MACDIndicator.MACD).getConfiguration().indicatorName()).isEqualTo("MACD");
		assertThatThrownBy(() -> macd.get("UNKNOWN")).isInstanceOf(IllegalArgumentException.class);
		// 就绪语义：DIFF 与 DEA 就绪才算就绪（缓存攒满前不就绪）
		assertThat(macd.isReady()).isFalse();
	}

}
