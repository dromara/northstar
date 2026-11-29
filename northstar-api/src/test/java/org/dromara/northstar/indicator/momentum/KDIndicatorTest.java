package org.dromara.northstar.indicator.momentum;

import static org.assertj.core.api.Assertions.assertThat;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.junit.jupiter.api.Test;

class KDIndicatorTest {
	
	Contract c = Contract.builder().build();

	@Test
	void testGrouping() {
		KDIndicator kd = new KDIndicator(c, Interval.M1, 9, 3, 3);
		// K、D线同属一个指标组，且绘制在副图
		assertThat(kd.get(KDIndicator.K).getConfiguration().group()).isEqualTo("KD");
		assertThat(kd.get(KDIndicator.K).getConfiguration().placement()).isEqualTo(IndicatorPlacement.SUB);
		assertThat(kd.get(KDIndicator.D).getConfiguration().group()).isEqualTo("KD");
		assertThat(kd.get(KDIndicator.D).getConfiguration().placement()).isEqualTo(IndicatorPlacement.SUB);
	}

}
