package org.dromara.northstar.review;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.SnapshotIndicator;
import org.dromara.northstar.common.model.review.SnapshotIndicatorPoint;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.momentum.KDIndicator;
import org.dromara.northstar.indicator.momentum.RSIIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.trend.EMAIndicator;
import org.dromara.northstar.indicator.trend.MACDIndicator;
import org.dromara.northstar.indicator.trend.MAIndicator;
import org.dromara.northstar.indicator.trend.SMAIndicator;
import org.dromara.northstar.indicator.volatility.BOLLIndicator;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 指标序列计算器：按调用方传入的指标规格（来自用户的图表偏好预设），
 * 用 northstar-api 指标框架在服务端重算指标序列，保证与前端图表口径一致。
 */
@Slf4j
@Component
public class IndicatorSeriesCalculator {

	/**
	 * 计算指标序列
	 * @param contract	合约
	 * @param interval	K线周期
	 * @param bars		K线序列（升序）
	 * @param specs		指标规格清单
	 * @return			各指标的数值序列（不支持的指标类型跳过并告警）
	 */
	public List<SnapshotIndicator> calculate(Contract contract, Interval interval, List<Bar> bars, List<IndicatorSpec> specs) {
		if(specs == null || specs.isEmpty() || bars.isEmpty()) {
			return List.of();
		}
		List<SnapshotIndicator> result = new ArrayList<>();
		for(IndicatorSpec spec : specs) {
			try {
				result.add(calculateOne(contract, interval, bars, spec));
			} catch (Exception e) {
				log.warn("指标[{}]重算失败，已跳过：{}", spec.type(), e.getMessage());
			}
		}
		return result.stream().filter(item -> item != null).toList();
	}

	private SnapshotIndicator calculateOne(Contract contract, Interval interval, List<Bar> bars, IndicatorSpec spec) {
		int cacheLength = bars.size() + 8;
		Configuration cfg = Configuration.builder()
				.indicatorName(spec.type())
				.contract(contract)
				.interval(interval)
				.cacheLength(cacheLength)
				.build();
		Map<String, Object> params = spec.params() == null ? Map.of() : spec.params();
		String type = spec.type() == null ? "" : spec.type().trim().toUpperCase();
		List<Indicator> lines = switch(type) {
			case "MA" -> List.of(new MAIndicator(cfg, intParam(params, 20, "period", "p1")));
			case "EMA" -> List.of(new EMAIndicator(cfg, intParam(params, 20, "period", "p1")));
			case "SMA" -> List.of(new SMAIndicator(cfg, intParam(params, 20, "period", "p1"), intParam(params, 1, "weight", "p2")));
			case "RSI" -> List.of(new RSIIndicator(contract, interval, intParam(params, 14, "period", "p1")));
			case "KD", "KDJ" -> {
				KDIndicator kd = new KDIndicator(contract, interval, intParam(params, 9, "period", "p1"),
						intParam(params, 3, "m1", "p2"), intParam(params, 3, "m2", "p3"));
				yield List.of(kd.getK(), kd.getD());
			}
			case "MACD" -> {
				MACDIndicator macd = new MACDIndicator(cfg,
						new EMAIndicator(cfg.toBuilder().indicatorName("MACD_fast").visible(false).build(), intParam(params, 12, "short", "p1")),
						new EMAIndicator(cfg.toBuilder().indicatorName("MACD_slow").visible(false).build(), intParam(params, 26, "long", "p2")),
						intParam(params, 9, "signal", "p3"));
				yield List.of(macd.getDiffLine(), macd.getDeaLine(), macd);
			}
			case "BOLL" -> {
				BOLLIndicator boll = new BOLLIndicator(contract, interval, intParam(params, 20, "period", "p1"),
						doubleParam(params, 2, "multiplier", "p2"));
				yield List.of(boll.getMid(), boll.getUpper(), boll.getLower());
			}
			default -> {
				log.warn("不支持的指标类型[{}]，已跳过重算", spec.type());
				yield null;
			}
		};
		if(lines == null) {
			return null;
		}
		// 依赖先行更新（与 IndicatorValueUpdateHelper 的递归逻辑一致），每根K线按指标线自身的值类型取价
		List<Indicator> all = flatten(lines);
		for(Bar bar : bars) {
			all.forEach(indicator -> indicator.update(
					Num.of(indicator.getConfiguration().valueType().resolve(bar), bar.actionTimestamp(), bar.unstable())));
		}
		// 各指标线按时间戳对齐合并为时点序列（TreeMap 保证升序，框架 getData() 顺序不依赖）
		Map<Long, Map<String, Double>> pointMap = new TreeMap<>();
		for(Indicator line : lines) {
			String lineName = line.getConfiguration().indicatorName();
			for(Num num : line.getData()) {
				if(num.isNaN()) {
					continue;
				}
				pointMap.computeIfAbsent(num.timestamp(), _ -> new LinkedHashMap<>())
						.put(lineName, num.value());
			}
		}
		String name = lines.size() == 1 ? type + intParam(params, defaultPeriodOf(type), "period", "p1") : type;
		return new SnapshotIndicator(name, type, params, pointMap.entrySet().stream()
				.map(entry -> new SnapshotIndicatorPoint(entry.getKey(), entry.getValue()))
				.toList());
	}

	/** 各类指标主周期的缺省值（仅用于序列命名与实际计算口径一致） */
	private static int defaultPeriodOf(String type) {
		return switch(type) {
			case "RSI" -> 14;
			case "KD", "KDJ" -> 9;
			default -> 20;
		};
	}

	/** 依赖树按拓扑序展平（依赖在前） */
	private List<Indicator> flatten(List<Indicator> roots) {
		List<Indicator> ordered = new ArrayList<>();
		for(Indicator root : roots) {
			flattenInto(root, ordered);
		}
		return ordered.stream().distinct().toList();
	}

	private void flattenInto(Indicator indicator, List<Indicator> ordered) {
		for(Indicator dep : indicator.dependencies()) {
			flattenInto(dep, ordered);
		}
		ordered.add(indicator);
	}

	/**
	 * 取整型参数：按给定 key 顺序取第一个存在的值（命名 key 优先，p1..p6 位置 key 兜底）
	 */
	private static int intParam(Map<String, Object> params, int defaultValue, String... keys) {
		Object value = firstValue(params, keys);
		if(value instanceof Number num) {
			return num.intValue();
		}
		if(value instanceof String str && !str.isBlank()) {
			return Integer.parseInt(str.trim());
		}
		return defaultValue;
	}

	/**
	 * 取浮点参数：按给定 key 顺序取第一个存在的值（命名 key 优先，p1..p6 位置 key 兜底）
	 */
	private static double doubleParam(Map<String, Object> params, double defaultValue, String... keys) {
		Object value = firstValue(params, keys);
		if(value instanceof Number num) {
			return num.doubleValue();
		}
		if(value instanceof String str && !str.isBlank()) {
			return Double.parseDouble(str.trim());
		}
		return defaultValue;
	}

	private static Object firstValue(Map<String, Object> params, String... keys) {
		for(String key : keys) {
			Object value = params.get(key);
			if(value != null) {
				return value;
			}
		}
		return null;
	}
}
