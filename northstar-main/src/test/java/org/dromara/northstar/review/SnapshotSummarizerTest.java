package org.dromara.northstar.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.model.review.SnapshotBar;
import org.dromara.northstar.common.model.review.SnapshotIndicator;
import org.dromara.northstar.common.model.review.SnapshotIndicatorPoint;
import org.junit.jupiter.api.Test;

class SnapshotSummarizerTest {

	private final SnapshotSummarizer summarizer = new SnapshotSummarizer();

	private static List<SnapshotBar> bars(int count) {
		List<SnapshotBar> bars = new ArrayList<>();
		long base = 1_700_000_000_000L;
		for(int i = 0; i < count; i++) {
			double price = 3500 + i;
			bars.add(new SnapshotBar(base + i * 60_000L, price, price + 5, price - 5, price + 2, 1000 + i, 0));
		}
		return bars;
	}

	@Test
	void shouldMarkHoldingWindowAndPoints() {
		List<SnapshotBar> bars = bars(60);
		String summary = summarizer.summarize(bars, List.of(), 45, 55);
		assertThat(summary).contains("【持仓窗口】第46根至第56根");
		assertThat(summary).contains("[开仓]").contains("[平仓]").contains("[持仓中]");
		assertThat(summary).contains("【趋势】共60根");
		// 60根全部落在最近60根窗口内时无聚合段
		assertThat(summary).doesNotContain("【早期K线聚合】");
	}

	@Test
	void shouldAggregateOlderBarsBeyondRecentWindow() {
		List<SnapshotBar> bars = bars(100);
		String summary = summarizer.summarize(bars, List.of(), -1, -1);
		assertThat(summary).contains("【早期K线聚合】");
		assertThat(summary).contains("#1-10");
		assertThat(summary).contains("【近期K线】");
		assertThat(summary).doesNotContain("【持仓窗口】");
	}

	@Test
	void shouldTagMacdGoldenCross() {
		List<SnapshotBar> bars = bars(10);
		List<SnapshotIndicatorPoint> series = List.of(
				new SnapshotIndicatorPoint(bars.get(7).time(), Map.of("MACD_diff", 1.0, "MACD_dea", 2.0, "MACD", -2.0)),
				new SnapshotIndicatorPoint(bars.get(8).time(), Map.of("MACD_diff", 1.5, "MACD_dea", 2.0, "MACD", -1.0)),
				new SnapshotIndicatorPoint(bars.get(9).time(), Map.of("MACD_diff", 2.5, "MACD_dea", 2.0, "MACD", 1.0)));
		SnapshotIndicator macd = new SnapshotIndicator("MACD", "MACD", Map.of(), series);
		String summary = summarizer.summarize(bars, List.of(macd), -1, -1);
		assertThat(summary).contains("金叉").contains("多头区");
	}

	@Test
	void shouldTagRsiOverbought() {
		List<SnapshotBar> bars = bars(10);
		List<SnapshotIndicatorPoint> series = List.of(
				new SnapshotIndicatorPoint(bars.get(9).time(), Map.of("RSI", 82.0)));
		SnapshotIndicator rsi = new SnapshotIndicator("RSI14", "RSI", Map.of(), series);
		String summary = summarizer.summarize(bars, List.of(rsi), -1, -1);
		assertThat(summary).contains("超买");
	}

	@Test
	void shouldHandleEmptyBars() {
		String summary = summarizer.summarize(List.of(), List.of(), -1, -1);
		assertThat(summary).contains("无数据");
	}
}
