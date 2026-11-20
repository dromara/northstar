package org.dromara.northstar.review;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.IndicatorMetadata;
import org.dromara.northstar.common.model.TimeSeriesValue;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.common.model.review.IndicatorVO;
import org.springframework.stereotype.Component;

/**
 * 图表上下文摘要压缩器：把 {@link ChartVO}（服务端重算的完整K线/指标序列）压缩为供 LLM 的文本摘要
 * （复盘总结与入场断言共用），目标单次调用 Prompt 控制在 2K~4K tokens。
 * <p>
 * 压缩规则：
 * <ul>
 * <li>K线：最近 {@value #RECENT_BARS} 根全量（OHLCV），更早的按 {@value #AGGREGATE_SIZE} 根聚合为
 * 区间统计（区间高低点、总成交量）；整体附加趋势描述（涨跌幅、最高/最低及位置）。</li>
 * <li>指标：按指标组聚合后，每组给最新 3 根的值 + 规则判定的关键形态标签（金叉/死叉/超买超卖/突破布林轨等）。</li>
 * <li>复盘场景额外标注「持仓窗口」（第几根至第几根）与开/平仓点时点的指标值。</li>
 * </ul>
 */
@Component
public class SnapshotSummarizer {

	static final int RECENT_BARS = 60;
	static final int AGGREGATE_SIZE = 10;
	private static final DateTimeFormatter DT_FORMAT = DateTimeFormatter.ofPattern("MM-dd HH:mm");

	/** 指标组的时点数值（组内各指标线名 → 值） */
	private record IndicatorPoint(long time, Map<String, Double> values) {}

	/** 指标组（多线指标如 MACD 为一组） */
	private record IndicatorGroup(String name, String type, List<IndicatorPoint> series) {}

	/**
	 * 生成摘要
	 * @param chart			图表数据（K线 + 指标序列）
	 * @param openIndex		开仓点下标（断言场景传 -1 表示无持仓窗口）
	 * @param closeIndex	平仓点下标（断言场景传 -1）
	 * @return				压缩后的文本摘要
	 */
	public String summarize(ChartVO chart, int openIndex, int closeIndex) {
		StringBuilder sb = new StringBuilder();
		List<BarVO> bars = chart == null ? List.of() : chart.bars();
		if(bars.isEmpty()) {
			sb.append("【K线】无数据（历史行情不可用）\n");
			return sb.toString();
		}
		appendTrend(sb, bars);
		if(openIndex >= 0 && closeIndex >= openIndex) {
			sb.append(String.format("【持仓窗口】第%d根至第%d根（共%d根），开仓点=第%d根，平仓点=第%d根%n",
					openIndex + 1, closeIndex + 1, closeIndex - openIndex + 1, openIndex + 1, closeIndex + 1));
		}
		appendBars(sb, bars, openIndex, closeIndex);
		appendIndicators(sb, bars, groupByIndicator(chart.indicators()), openIndex, closeIndex);
		return sb.toString();
	}

	/** 指标线按组聚合：组内各线的数值按时间戳合并为时点序列（TreeMap 保证升序） */
	private List<IndicatorGroup> groupByIndicator(List<IndicatorVO> indicators) {
		Map<String, IndicatorGroup> groups = new LinkedHashMap<>();
		Map<String, TreeMap<Long, Map<String, Double>>> seriesMap = new LinkedHashMap<>();
		for(IndicatorVO indicator : indicators == null ? List.<IndicatorVO>of() : indicators) {
			IndicatorMetadata meta = indicator.metadata();
			String group = meta.getGroup() == null || meta.getGroup().isBlank() ? meta.getName() : meta.getGroup();
			groups.computeIfAbsent(group, _ -> new IndicatorGroup(group, meta.getSpecType(), List.of()));
			TreeMap<Long, Map<String, Double>> points = seriesMap.computeIfAbsent(group, _ -> new TreeMap<>());
			for(TimeSeriesValue tv : indicator.data()) {
				points.computeIfAbsent(tv.getTimestamp(), _ -> new LinkedHashMap<>())
						.put(meta.getName(), tv.getValue());
			}
		}
		return groups.values().stream()
				.map(group -> new IndicatorGroup(group.name(), group.type(),
						seriesMap.get(group.name()).entrySet().stream()
								.map(entry -> new IndicatorPoint(entry.getKey(), entry.getValue()))
								.toList()))
				.toList();
	}

	private void appendTrend(StringBuilder sb, List<BarVO> bars) {
		BarVO first = bars.getFirst();
		BarVO last = bars.getLast();
		double high = Double.MIN_VALUE, low = Double.MAX_VALUE;
		int highIdx = 0, lowIdx = 0;
		for(int i = 0; i < bars.size(); i++) {
			BarVO bar = bars.get(i);
			if(bar.getHigh() > high) { high = bar.getHigh(); highIdx = i; }
			if(bar.getLow() < low) { low = bar.getLow(); lowIdx = i; }
		}
		double changePct = first.getOpen() == 0 ? 0 : (last.getClose() - first.getOpen()) / first.getOpen() * 100;
		sb.append(String.format("【趋势】共%d根，区间%s ~ %s，涨跌幅%.2f%%，最高%.2f(第%d根)，最低%.2f(第%d根)，最新收盘%.2f%n",
				bars.size(), fmtTime(first.getTimestamp()), fmtTime(last.getTimestamp()), changePct, high, highIdx + 1, low, lowIdx + 1,
				last.getClose()));
	}

	private void appendBars(StringBuilder sb, List<BarVO> bars, int openIndex, int closeIndex) {
		int recentFrom = Math.max(0, bars.size() - RECENT_BARS);
		if(recentFrom > 0) {
			sb.append("【早期K线聚合】（每").append(AGGREGATE_SIZE).append("根一组：开/高/低/收/总量）\n");
			for(int i = 0; i < recentFrom; i += AGGREGATE_SIZE) {
				int end = Math.min(i + AGGREGATE_SIZE, recentFrom);
				List<BarVO> group = bars.subList(i, end);
				double high = group.stream().mapToDouble(BarVO::getHigh).max().orElse(0);
				double low = group.stream().mapToDouble(BarVO::getLow).min().orElse(0);
				double vol = group.stream().mapToDouble(BarVO::getVolume).sum();
				sb.append(String.format("#%d-%d %.2f/%.2f/%.2f/%.2f/%.0f%n",
						i + 1, end, group.getFirst().getOpen(), high, low, group.getLast().getClose(), vol));
			}
		}
		sb.append("【近期K线】（序号 时间 开/高/低/收/量）\n");
		for(int i = recentFrom; i < bars.size(); i++) {
			BarVO bar = bars.get(i);
			sb.append(String.format("#%d %s %.2f/%.2f/%.2f/%.2f/%.0f%s%n",
					i + 1, fmtTime(bar.getTimestamp()), bar.getOpen(), bar.getHigh(), bar.getLow(), bar.getClose(), bar.getVolume(),
					marker(i, openIndex, closeIndex)));
		}
	}

	private void appendIndicators(StringBuilder sb, List<BarVO> bars, List<IndicatorGroup> indicators,
			int openIndex, int closeIndex) {
		if(indicators.isEmpty()) {
			return;
		}
		sb.append("【指标】\n");
		for(IndicatorGroup indicator : indicators) {
			List<IndicatorPoint> series = indicator.series();
			if(series.isEmpty()) {
				continue;
			}
			sb.append(indicator.name()).append(": 最新3根 ");
			List<IndicatorPoint> tail = series.subList(Math.max(0, series.size() - 3), series.size());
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
	private void appendPointValues(StringBuilder sb, List<IndicatorPoint> series, List<BarVO> bars,
			int barIndex, String label) {
		if(barIndex < 0 || barIndex >= bars.size()) {
			return;
		}
		long timestamp = bars.get(barIndex).getTimestamp();
		series.stream()
				.filter(point -> point.time() == timestamp)
				.findFirst()
				.ifPresent(point -> sb.append(' ').append(label).append('=').append(fmtPoint(point)));
	}

	private String fmtPoint(IndicatorPoint point) {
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
	private List<String> patternTags(IndicatorGroup indicator, List<BarVO> bars) {
		List<String> tags = new ArrayList<>();
		List<IndicatorPoint> series = indicator.series();
		String type = indicator.type() == null ? "" : indicator.type().toUpperCase();
		switch(type) {
			case "MACD" -> {
				double dif1 = lastValue(series, -2, "MACD_fast_diff", "MACD_diff", "DIFF", "DIF");
				double dea1 = lastValue(series, -2, "MACD_slow_dea", "MACD_dea", "DEA");
				double dif0 = lastValue(series, -1, "MACD_fast_diff", "MACD_diff", "DIFF", "DIF");
				double dea0 = lastValue(series, -1, "MACD_slow_dea", "MACD_dea", "DEA");
				if(!Double.isNaN(dif1) && !Double.isNaN(dea1) && !Double.isNaN(dif0) && !Double.isNaN(dea0)) {
					if(dif1 <= dea1 && dif0 > dea0) tags.add("金叉");
					if(dif1 >= dea1 && dif0 < dea0) tags.add("死叉");
					tags.add(dif0 > dea0 ? "多头区" : "空头区");
				}
			}
			case "RSI" -> {
				double rsi = singleLineValue(series, -1);
				if(!Double.isNaN(rsi)) {
					if(rsi >= 70) tags.add("超买");
					if(rsi <= 30) tags.add("超卖");
				}
			}
			case "BOLL" -> {
				double upper = lastValue(series, -1, "UPPER");
				double lower = lastValue(series, -1, "LOWER");
				double close = bars.getLast().getClose();
				if(!Double.isNaN(upper) && close > upper) tags.add("突破上轨");
				if(!Double.isNaN(lower) && close < lower) tags.add("跌破下轨");
			}
			case "MA", "EMA" -> {
				double ma = singleLineValue(series, -1);
				double close = bars.getLast().getClose();
				if(!Double.isNaN(ma)) {
					tags.add(close >= ma ? "价在线上" : "价在线下");
				}
			}
			default -> { }
		}
		return tags;
	}

	/** 单线指标组取序列倒数第 n 根的值（组内只有一条线，直接取首个值），找不到返回 NaN */
	private double singleLineValue(List<IndicatorPoint> series, int fromEnd) {
		int index = series.size() + fromEnd;
		if(index < 0 || index >= series.size() || series.get(index).values().isEmpty()) {
			return Double.NaN;
		}
		return series.get(index).values().values().iterator().next();
	}

	/** 取序列倒数第 n 根（-1 为最新）中指定线名的值，找不到返回 NaN */
	private double lastValue(List<IndicatorPoint> series, int fromEnd, String... lineNames) {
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
