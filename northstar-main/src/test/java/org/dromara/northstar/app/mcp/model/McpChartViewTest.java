package org.dromara.northstar.app.mcp.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.TimeSeriesValue;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.common.model.review.IndicatorVO;
import org.junit.jupiter.api.Test;

class McpChartViewTest {

	@Test
	void truncatesBarsAndIndicatorSeriesToTheSameWindow() {
		ChartVO chart = chart(2);

		McpChartView view = McpChartView.of(chart, 2);

		assertThat(view.bars()).extracting(BarVO::getTimestamp).containsExactly(1000L, 2000L);
		assertThat(view.indicators().getFirst().data())
				.extracting(TimeSeriesValue::getTimestamp).containsExactly(1000L, 2000L);
		assertThat(view.total()).isEqualTo(3);
		assertThat(view.truncated()).isTrue();
	}

	@Test
	void clipsIndicatorSeriesToBarsWhenBelowLimit() {
		ChartVO chart = chart(1);

		McpChartView view = McpChartView.of(chart, 3);

		assertThat(view.bars()).hasSize(3);
		assertThat(view.indicators().getFirst().data())
				.extracting(TimeSeriesValue::getTimestamp).containsExactly(1000L, 2000L, 3000L);
		assertThat(view.total()).isEqualTo(3);
		assertThat(view.truncated()).isFalse();
	}

	@Test
	void omitsIndicatorsWhenChartHasNoBars() {
		ChartVO chart = new ChartVO(List.of(),
				List.of(new IndicatorVO(null, List.of(new TimeSeriesValue(1, 1000)))));

		McpChartView view = McpChartView.of(chart, 3);

		assertThat(view.bars()).isEmpty();
		assertThat(view.indicators()).isEmpty();
		assertThat(view.total()).isZero();
		assertThat(view.truncated()).isFalse();
	}

	private ChartVO chart(long indicatorStart) {
		List<BarVO> bars = List.of(bar(1000), bar(2000), bar(3000));
		List<TimeSeriesValue> values = List.of(
				new TimeSeriesValue(1, indicatorStart * 1000),
				new TimeSeriesValue(2, 2000),
				new TimeSeriesValue(3, 3000),
				new TimeSeriesValue(4, 4000));
		if (indicatorStart == 2) {
			values = List.of(new TimeSeriesValue(0, 0), new TimeSeriesValue(1, 1000),
					new TimeSeriesValue(2, 2000), new TimeSeriesValue(3, 3000));
		}
		return new ChartVO(bars, List.of(new IndicatorVO(null, values)));
	}

	private BarVO bar(long timestamp) {
		return BarVO.builder().timestamp(timestamp).build();
	}
}
