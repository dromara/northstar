package org.dromara.northstar.review;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.model.review.SnapshotBar;
import org.dromara.northstar.common.model.review.SnapshotIndicator;
import org.dromara.northstar.common.model.review.SnapshotIndicatorPoint;
import org.springframework.stereotype.Component;

/**
 * 图表上下文摘要压缩器：把完整K线/指标序列压缩为供 LLM 的文本摘要（复盘总结与入场断言共用），
 * 目标单次调用 Prompt 控制在 2K~4K tokens。
 * <p>
 * 压缩规则：
 * <ul>
 * <li>K线：最近 {@value #RECENT_BARS} 根全量（OHLCV），更早的按 {@value #AGGREGATE_SIZE} 根聚合为
 * 区间统计（区间高低点、总成交量）；整体附加趋势描述（涨跌幅、最高/最低及位置）。</li>
 * <li>指标：每个指标给最新 3 根的值 + 规则判定的关键形态标签（金叉/死叉/超买超卖/突破布林轨等）。</li>
 * <li>复盘场景额外标注「持仓窗口」（第几根至第几根）与开/平仓点时点的指标值。</li>
 * </ul>
 */
@Component
public class SnapshotSummarizer {

	static final int RECENT_BARS = 60;
	static final int AGGREGATE_SIZE = 10;
	private static final DateTimeFormatter DT_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

	/**
	 * 生成摘要
	 * @param bars			K线序列（升序）
	 * @param indicators	指标序列
	 * @param openIndex		开仓点下标（断言场景传 -1 表示无持仓窗口）
	 * @param closeIndex	平仓点下标（断言场景传 -1）
	 * @return				压缩后的文本摘要
	 */
	public String summarize(List<SnapshotBar> bars, List<SnapshotIndicator> indicators, int openIndex, int closeIndex) {
		StringBuilder sb = new StringBuilder();
		if(bars == null || bars.isEmpty()) {
			sb.append("【K线】无数据（历史行情不可用）\n");
			return sb.toString();
		}
		appendTrend(sb, bars);
		if(openIndex >= 0 && closeIndex >= openIndex) {
			sb.append(String.format("【持仓窗口】第%d根至第%d根（共%d根），开仓点=第%d根，平仓点=第%d根%n",
					openIndex + 1, closeIndex + 1, closeIndex - openIndex + 1, openIndex + 1, closeIndex + 1));
		}
		appendBars(sb, bars, openIndex, closeIndex);
		appendIndicators(sb, bars, indicators, openIndex, closeIndex);
		return sb.toString();
	}

	private void appendTrend(StringBuilder sb, List<SnapshotBar> bars) {
		SnapshotBar first = bars.getFirst();
		SnapshotBar last = bars.getLast();
		double high = Double.MIN_VALUE, low = Double.MAX_VALUE;
		int highIdx = 0, lowIdx = 0;
		for(int i = 0; i < bars.size(); i++) {
			SnapshotBar bar = bars.get(i);
			if(bar.high() > high) { high = bar.high(); highIdx = i; }
			if(bar.low() < low) { low = bar.low(); lowIdx = i; }
		}
		double changePct = first.open() == 0 ? 0 : (last.close() - first.open()) / first.open() * 100;
		sb.append(String.format("【趋势】共%d根，区间%s ~ %s，涨跌幅%.2f%%，最高%.2f(第%d根)，最低%.2f(第%d根)，最新收盘%.2f%n",
				bars.size(), fmtTime(first.time()), fmtTime(last.time()), changePct, high, highIdx + 1, low, lowIdx + 1,
				last.close()));
	}

	private void appendBars(StringBuilder sb, List<SnapshotBar> bars, int openIndex, int closeIndex) {
		int recentFrom = Math.max(0, bars.size() - RECENT_BARS);
		if(recentFrom > 0) {
			sb.append("【早期K线聚合】（每").append(AGGREGATE_SIZE).append("根一组：开/高/低/收/总量）\n");
			for(int i = 0; i < recentFrom; i += AGGREGATE_SIZE) {
				int end = Math.min(i + AGGREGATE_SIZE, recentFrom);
				List<SnapshotBar> group = bars.subList(i, end);
				double high = group.stream().mapToDouble(SnapshotBar::high).max().orElse(0);
				double low = group.stream().mapToDouble(SnapshotBar::low).min().orElse(0);
				double vol = group.stream().mapToDouble(SnapshotBar::volume).sum();
				sb.append(String.format("#%d-%d %.2f/%.2f/%.2f/%.2f/%.0f%n",
						i + 1, end, group.getFirst().open(), high, low, group.getLast().close(), vol));
			}
		}
		sb.append("【近期K线】（序号 时间 开/高/低/收/量）\n");
		for(int i = recentFrom; i < bars.size(); i++) {
			SnapshotBar bar = bars.get(i);
			sb.append(String.format("#%d %s %.2f/%.2f/%.2f/%.2f/%.0f%s%n",
					i + 1, fmtTime(bar.time()), bar.open(), bar.high(), bar.low(), bar.close(), bar.volume(),
					marker(i, openIndex, closeIndex)));
		}
	}

	private void appendIndicators(StringBuilder sb, List<SnapshotBar> bars, List<SnapshotIndicator> indicators,
			int openIndex, int closeIndex) {
		if(indicators == null || indicators.isEmpty()) {
			return;
		}
		sb.append("【指标】\n");
		for(SnapshotIndicator indicator : indicators) {
			List<SnapshotIndicatorPoint> series = indicator.series();
			if(series == null || series.isEmpty()) {
				continue;
			}
			sb.append(indicator.name()).append(": 最新3根 ");
			List<SnapshotIndicatorPoint> tail = series.subList(Math.max(0, series.size() - 3), series.size());
			sb.append(tail.stream().map(this::fmtPoint).toList());
			List<String> tags = patternTags(indicator, bars);
			if(!tags.isEmpty()) {
				sb.append(" 形态[").append(String.join("、", tags)).append("]");
			}
			appendPointValues(sb, series, bars, openIndex, "开仓点");
			appendPointValues(sb, series, bars, closeIndex, "平仓点");
			sb.append('\n');
		}
	}

	/** 复盘场景：输出开/平仓点时点的指标值 */
	private void appendPointValues(StringBuilder sb, List<SnapshotIndicatorPoint> series, List<SnapshotBar> bars,
			int barIndex, String label) {
		if(barIndex < 0 || barIndex >= bars.size()) {
			return;
		}
		long timestamp = bars.get(barIndex).time();
		series.stream()
				.filter(point -> point.time() == timestamp)
				.findFirst()
				.ifPresent(point -> sb.append(' ').append(label).append('=').append(fmtPoint(point)));
	}

	private String fmtPoint(SnapshotIndicatorPoint point) {
		StringBuilder sb = new StringBuilder("{");
		boolean first = true;
		for(Map.Entry<String, Double> entry : point.values().entrySet()) {
			if(!first) {
				sb.append(',');
			}
			sb.append(entry.getKey()).append('=').append(String.format("%.4f", entry.getValue()));
			first = false;
		}
		return sb.append('}').toString();
	}

	/** 规则判定的关键形态标签（不依赖 LLM 发现） */
	private List<String> patternTags(SnapshotIndicator indicator, List<SnapshotBar> bars) {
		List<String> tags = new ArrayList<>();
		List<SnapshotIndicatorPoint> series = indicator.series();
		String type = indicator.type() == null ? "" : indicator.type().toUpperCase();
		switch(type) {
			case "MACD" -> {
				double dif1 = lastValue(series, -2, "MACD_fast_diff", "DIFF", "DIF");
				double dea1 = lastValue(series, -2, "MACD_slow_dea", "DEA");
				double dif0 = lastValue(series, -1, "MACD_fast_diff", "DIFF", "DIF");
				double dea0 = lastValue(series, -1, "MACD_slow_dea", "DEA");
				if(!Double.isNaN(dif1) && !Double.isNaN(dea1) && !Double.isNaN(dif0) && !Double.isNaN(dea0)) {
					if(dif1 <= dea1 && dif0 > dea0) tags.add("金叉");
					if(dif1 >= dea1 && dif0 < dea0) tags.add("死叉");
					tags.add(dif0 > dea0 ? "多头区" : "空头区");
				}
			}
			case "RSI" -> {
				double rsi = lastValue(series, -1, "RSI");
				if(!Double.isNaN(rsi)) {
					if(rsi >= 70) tags.add("超买");
					if(rsi <= 30) tags.add("超卖");
				}
			}
			case "BOLL" -> {
				double upper = lastValue(series, -1, "UPPER");
				double lower = lastValue(series, -1, "LOWER");
				double close = bars.getLast().close();
				if(!Double.isNaN(upper) && close > upper) tags.add("突破上轨");
				if(!Double.isNaN(lower) && close < lower) tags.add("跌破下轨");
			}
			case "MA", "EMA" -> {
				double ma = lastValue(series, -1, type);
				double close = bars.getLast().close();
				if(!Double.isNaN(ma)) {
					tags.add(close >= ma ? "价在线上" : "价在线下");
				}
			}
			default -> { }
		}
		return tags;
	}

	/** 取序列倒数第 n 根（-1 为最新）中指定线名的值，找不到返回 NaN */
	private double lastValue(List<SnapshotIndicatorPoint> series, int fromEnd, String... lineNames) {
		int index = series.size() + fromEnd;
		if(index < 0 || index >= series.size()) {
			return Double.NaN;
		}
		Map<String, Double> values = series.get(index).values();
		for(String name : lineNames) {
			Double value = values.get(name);
			if(value != null) {
				return value;
			}
		}
		// 大小写/命名差异兜底：按后缀匹配
		for(String name : lineNames) {
			for(Map.Entry<String, Double> entry : values.entrySet()) {
				if(entry.getKey().toUpperCase().endsWith(name.toUpperCase())) {
					return entry.getValue();
				}
			}
		}
		return Double.NaN;
	}

	private static String marker(int index, int openIndex, int closeIndex) {
		if(index == openIndex && index == closeIndex) {
			return " [开仓&平仓]";
		}
		if(index == openIndex) {
			return " [开仓]";
		}
		if(index == closeIndex) {
			return " [平仓]";
		}
		if(openIndex >= 0 && index > openIndex && index < closeIndex) {
			return " [持仓中]";
		}
		return "";
	}

	static String fmtTime(long timestamp) {
		return LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault()).format(DT_FORMAT);
	}
}
