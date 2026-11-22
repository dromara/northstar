package org.dromara.northstar.indicator;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBarSeriesBuilder;

/**
 * ta4j对照测试支撑：生成确定性的合成行情，分别构造 ta4j BarSeries 与 northstar K线，
 * 并提供按指标依赖树逐K线驱动的工具方法（与复盘 IndicatorSeriesCalculator 的驱动方式一致）
 */
public final class Ta4jTestSupport {

	public static final Contract CONTRACT = Contract.builder().build();

	private Ta4jTestSupport() {}

	public record Ohlcv(double open, double high, double low, double close, double volume) {}

	/** 生成固定种子的随机游走行情，保证测试可重复 */
	public static List<Ohlcv> randomWalk(int count, long seed) {
		Random rand = new Random(seed);
		List<Ohlcv> data = new ArrayList<>(count);
		double price = 3500;
		for(int i = 0; i < count; i++) {
			double open = price;
			double close = open + (rand.nextDouble() - 0.5) * 16;
			double high = Math.max(open, close) + rand.nextDouble() * 5;
			double low = Math.min(open, close) - rand.nextDouble() * 5;
			double volume = 500 + rand.nextDouble() * 1000;
			data.add(new Ohlcv(open, high, low, close, volume));
			price = close;
		}
		return data;
	}

	public static BarSeries toTa4jSeries(List<Ohlcv> data) {
		BarSeries series = new BaseBarSeriesBuilder().withName("test").build();
		long base = 1_700_000_000_000L;
		for(int i = 0; i < data.size(); i++) {
			Ohlcv d = data.get(i);
			series.addBar(series.barBuilder()
					.timePeriod(Duration.ofMinutes(1))
					.endTime(Instant.ofEpochMilli(base + i * 60_000L))
					.openPrice(d.open())
					.highPrice(d.high())
					.lowPrice(d.low())
					.closePrice(d.close())
					.volume(d.volume())
					.build());
		}
		return series;
	}

	public static List<Bar> toBars(List<Ohlcv> data) {
		long base = 1_700_000_000_000L;
		List<Bar> bars = new ArrayList<>(data.size());
		for(int i = 0; i < data.size(); i++) {
			Ohlcv d = data.get(i);
			bars.add(Bar.builder()
					.contract(CONTRACT)
					.actionDay(LocalDate.of(2023, 11, 14))
					.actionTime(LocalTime.of(9, 0).plusMinutes(i))
					.tradingDay(LocalDate.of(2023, 11, 14))
					.actionTimestamp(base + i * 60_000L)
					.openPrice(d.open())
					.highPrice(d.high())
					.lowPrice(d.low())
					.closePrice(d.close())
					.volumeDelta(d.volume())
					.build());
		}
		return bars;
	}

	/** 按依赖树拓扑序（依赖在前）逐根K线驱动指标，与服务端重算口径一致 */
	public static void updateTree(Indicator root, Bar bar) {
		for(Indicator indicator : flatten(root)) {
			indicator.update(org.dromara.northstar.indicator.model.Num.of(
					indicator.getConfiguration().valueType().resolve(bar), bar.actionTimestamp(), bar.unstable()));
		}
	}

	public static void updateTree(Indicator root, List<Bar> bars) {
		updateTree(List.of(root), bars);
	}

	/** 多根指标线共同驱动（多值指标的指标线不属于本体依赖树，需要作为独立根传入） */
	public static void updateTree(List<Indicator> roots, List<Bar> bars) {
		List<Indicator> ordered = roots.stream().flatMap(root -> flatten(root).stream()).distinct().toList();
		bars.forEach(bar -> ordered.forEach(indicator -> indicator.update(org.dromara.northstar.indicator.model.Num.of(
				indicator.getConfiguration().valueType().resolve(bar), bar.actionTimestamp(), bar.unstable()))));
	}

	/** 测试用配置：缓存长度覆盖整个序列，避免序列被截断 */
	public static org.dromara.northstar.indicator.model.Configuration cfg(String name, int cacheLength) {
		return org.dromara.northstar.indicator.model.Configuration.builder()
				.indicatorName(name).contract(CONTRACT).interval(org.dromara.northstar.common.constant.Interval.M1)
				.cacheLength(cacheLength).build();
	}

	private static List<Indicator> flatten(Indicator root) {
		List<Indicator> ordered = new ArrayList<>();
		flattenInto(root, ordered);
		return ordered.stream().distinct().toList();
	}

	private static void flattenInto(Indicator indicator, List<Indicator> ordered) {
		for(Indicator dep : indicator.dependencies()) {
			flattenInto(dep, ordered);
		}
		ordered.add(indicator);
	}

	/** 指标线的数值序列（按时间升序） */
	public static List<Double> values(Indicator line) {
		return line.getData().stream()
				.sorted((a, b) -> Long.compare(a.timestamp(), b.timestamp()))
				.map(num -> num.value())
				.toList();
	}
}
