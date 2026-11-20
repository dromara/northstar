package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.IndicatorMetadata;
import org.dromara.northstar.common.model.TimeSeriesValue;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.common.model.review.IndicatorVO;
import org.junit.jupiter.api.Test;

class SnapshotSummarizerTest {

	private final SnapshotSummarizer summarizer = new SnapshotSummarizer();

	private static List<BarVO> bars(int count) {
		List<BarVO> bars = new ArrayList<>();
		long base = 1_700_000_000_000L;
		for(int i = 0; i < count; i++) {
			double price = 3500 + i;
			bars.add(BarVO.builder()
					.timestamp(base + i * 60_000L)
					.open(price)
					.high(price + 5)
					.low(price - 5)
					.close(price + 2)
					.volume(1000 + i)
					.build());
		}
		return bars;
	}

	/** 构造单线指标（如 MA20、RSI14） */
	private static IndicatorVO singleLine(String name, String specType, List<BarVO> bars, int fromIndex, double... values) {
		List<TimeSeriesValue> data = new ArrayList<>();
		for(int i = 0; i < values.length; i++) {
			data.add(new TimeSeriesValue(values[i], bars.get(fromIndex + i).getTimestamp()));
		}
		return new IndicatorVO(IndicatorMetadata.builder().name(name).group(name).specType(specType).build(), data);
	}

	@Test
	void shouldMarkHoldingWindowAndPoints() {
		ChartVO chart = new ChartVO(bars(60), List.of());
		String summary = summarizer.summarize(chart, 45, 55);
		assertThat(summary).contains("【持仓窗口】第46根至第56根");
		assertThat(summary).contains("[开仓]").contains("[平仓]").contains("[持仓中]");
		assertThat(summary).contains("【趋势】共60根");
		// 60根全部落在最近60根窗口内时无聚合段
		assertThat(summary).doesNotContain("【早期K线聚合】");
	}

	@Test
	void shouldAggregateOlderBarsBeyondRecentWindow() {
		ChartVO chart = new ChartVO(bars(100), List.of());
		String summary = summarizer.summarize(chart, -1, -1);
		assertThat(summary).contains("【早期K线聚合】");
		assertThat(summary).contains("#1-10");
		assertThat(summary).contains("【近期K线】");
		assertThat(summary).doesNotContain("【持仓窗口】");
	}

	@Test
	void shouldTagMacdGoldenCross() {
		List<BarVO> bars = bars(10);
		// DIFF 在倒数第2根上穿 DEA（金叉），且最新 DIFF > DEA（多头区）
		List<IndicatorVO> macd = List.of(
				singleLine("DIFF", "MACD", bars, 7, 1.0, 1.5, 2.5),
				singleLine("DEA", "MACD", bars, 7, 2.0, 2.0, 2.0));
		// 同组多线合并为一个指标组
		macd.forEach(vo -> vo.metadata().setGroup("MACD"));
		ChartVO chart = new ChartVO(bars, macd);
		String summary = summarizer.summarize(chart, -1, -1);
		assertThat(summary).contains("金叉").contains("多头区");
	}

	@Test
	void shouldTagRsiOverbought() {
		List<BarVO> bars = bars(10);
		ChartVO chart = new ChartVO(bars, List.of(singleLine("RSI14", "RSI", bars, 9, 82.0)));
		String summary = summarizer.summarize(chart, -1, -1);
		assertThat(summary).contains("超买");
	}

	@Test
	void shouldHandleEmptyBars() {
		String summary = summarizer.summarize(new ChartVO(List.of(), List.of()), -1, -1);
		assertThat(summary).contains("无数据");
		assertThat(summarizer.summarize(null, -1, -1)).contains("无数据");
	}
}
