package org.dromara.northstar.review;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.IndicatorMetadata;
import org.dromara.northstar.common.model.TimeSeriesValue;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.IndicatorVO;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.constant.IndicatorType;
import org.dromara.northstar.indicator.momentum.CCIIndicator;
import org.dromara.northstar.indicator.momentum.DMIIndicator;
import org.dromara.northstar.indicator.momentum.KDIndicator;
import org.dromara.northstar.indicator.momentum.MTMIndicator;
import org.dromara.northstar.indicator.momentum.PSYIndicator;
import org.dromara.northstar.indicator.momentum.ROCIndicator;
import org.dromara.northstar.indicator.momentum.RSIIndicator;
import org.dromara.northstar.indicator.momentum.WRIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.trend.MACDIndicator;
import org.dromara.northstar.indicator.trend.BBIIndicator;
import org.dromara.northstar.indicator.trend.BIASIndicator;
import org.dromara.northstar.indicator.trend.DMAIndicator;
import org.dromara.northstar.indicator.trend.EMAIndicator;
import org.dromara.northstar.indicator.trend.MAIndicator;
import org.dromara.northstar.indicator.trend.PBXIndicator;
import org.dromara.northstar.indicator.trend.SARIndicator;
import org.dromara.northstar.indicator.trend.SMAIndicator;
import org.dromara.northstar.indicator.volatility.BOLLIndicator;
import org.dromara.northstar.indicator.volume.OBVIndicator;
import org.dromara.northstar.indicator.volume.SettlePriceIndicator;
import org.dromara.northstar.indicator.wave.ZigZagIndicator;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 指标序列计算器：按调用方传入的指标规格（来自用户的图表偏好预设），
 * 用 northstar-api 指标框架在服务端重算指标序列，输出 {@link IndicatorVO}（元数据 + 数值序列），
 * 供前端图表渲染与大模型摘要共用同一份数据，保证与图表口径一致。
 */
@Slf4j
@Component
public class IndicatorSeriesCalculator {

	/**
	 * 指标暖机参考根数：供调用方在可见窗口之前额外加载的K线数量（约覆盖 EMA 类指标 3 倍最长周期的收敛距离），
	 * 是目前唯一被引用的暖机方案——暖机段只参与计算不下发，避免窗口首根K线恰好成为 EMA 类指标播种点
	 */
	public static final int WARMUP_BARS = 150;

	/**
	 * 计算指标序列
	 * @param contract	合约
	 * @param interval	K线周期
	 * @param bars		K线序列（升序）
	 * @param specs		指标规格清单
	 * @return			各指标线的数值序列（一条线一个 {@link IndicatorVO}，多线指标以 group 聚合；不支持的指标类型跳过并告警）
	 */
	public List<IndicatorVO> calculate(Contract contract, Interval interval, List<Bar> bars, List<IndicatorSpec> specs) {
		return calculate(contract, interval, bars, specs, null);
	}

	/**
	 * 计算指标序列（支持暖机裁剪）
	 * @param contract		合约
	 * @param interval		K线周期
	 * @param bars			K线序列（升序，可含暖机前缀）
	 * @param specs			指标规格清单
	 * @param visibleFrom	可见窗口首根K线时间戳（可空）：早于该时间戳的K线只参与指标暖机计算，其数值不下发。
	 * 					用于解决窗口首根K线恰好是EMA类指标播种点时（如跨周末窗口样本过少），DIF/DEA归零爬坡的假象
	 * @return				各指标线的数值序列（一条线一个 {@link IndicatorVO}，多线指标以 group 聚合；不支持的指标类型跳过并告警）
	 */
	public List<IndicatorVO> calculate(Contract contract, Interval interval, List<Bar> bars, List<IndicatorSpec> specs, Long visibleFrom) {
		if(specs == null || specs.isEmpty() || bars.isEmpty()) {
			return List.of();
		}
		List<IndicatorVO> result = new ArrayList<>();
		for(IndicatorSpec spec : specs) {
			try {
				result.addAll(calculateOne(contract, interval, bars, spec, visibleFrom));
			} catch (Exception e) {
				log.warn("指标[{}]重算失败，已跳过：{}", spec.type(), e.getMessage());
			}
		}
		return result;
	}

	private List<IndicatorVO> calculateOne(Contract contract, Interval interval, List<Bar> bars, IndicatorSpec spec, Long visibleFrom) {
		Map<String, Object> params = spec.params() == null ? Map.of() : spec.params();
		String type = spec.type() == null ? "" : spec.type().trim().toUpperCase();
		// VOL/OI 不涉及指标框架，直接映射K线字段
		if("VOL".equals(type)) {
			return List.of(directLine(bars, type, type, LineStyle.BARS, IndicatorPlacement.SUB, Bar::volumeDelta, visibleFrom));
		}
		if("OI".equals(type)) {
			return List.of(directLine(bars, type, type, LineStyle.LINES, IndicatorPlacement.SUB, bar -> (double) bar.openInterest(), visibleFrom));
		}
		// ZIGZAG 需要前瞻未来K线，属于批量算法，不走指标框架的增量更新
		if("ZIGZAG".equals(type)) {
			int depth = intParam(params, 1, "depth", "p1");
			List<TimeSeriesValue> series = ZigZagIndicator.calc(bars, depth).stream()
					.filter(num -> !num.isNaN())
					.filter(num -> visibleFrom == null || num.timestamp() >= visibleFrom)
					.map(TimeSeriesValue::new)
					.sorted()
					.toList();
			// 线名带深度参数（如 ZIGZAG1），多周期展开时线名不冲突
			String lineName = displayName(type, params);
			return List.of(new IndicatorVO(IndicatorMetadata.builder()
					.name(lineName)
					.style(LineStyle.LINES)
					.group(type)
					.placement(IndicatorPlacement.MAIN)
					.type(IndicatorType.CONTINUOUS)
					.specType(type)
					.build(),
					series));
		}
		int cacheLength = bars.size() + 8;
		Configuration cfg = Configuration.builder()
				.indicatorName(type)
				.contract(contract)
				.interval(interval)
				.cacheLength(cacheLength)
				.build();
		String displayName = displayName(type, params);
		Object indicator = switch(type) {
			case "MA" -> new MAIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 20, "period", "p1"));
			case "EMA" -> new EMAIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 20, "period", "p1"));
			case "SMA" -> new SMAIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 20, "period", "p1"), intParam(params, 1, "weight", "p2"));
			case "RSI" -> new RSIIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 14, "period", "p1"));
			case "KD", "KDJ" -> new KDIndicator(cfg.toBuilder().indicatorName("KD").build(),
					intParam(params, 9, "period", "p1"), intParam(params, 3, "m1", "p2"), intParam(params, 3, "m2", "p3"));
			case "MACD" -> new MACDIndicator(cfg.toBuilder().indicatorName("MACD").build(),
					intParam(params, 12, "short", "p1"), intParam(params, 26, "long", "p2"), intParam(params, 9, "signal", "p3"));
			case "BOLL" -> new BOLLIndicator(cfg.toBuilder().indicatorName("BOLL").build(),
					intParam(params, 20, "period", "p1"), doubleParam(params, 2, "multiplier", "p2"));
			case "PBX" -> new PBXIndicator(cfg.toBuilder().indicatorName("PBX").build(),
					intParam(params, 4, "p1"), intParam(params, 6, "p2"), intParam(params, 9, "p3"),
					intParam(params, 13, "p4"), intParam(params, 18, "p5"), intParam(params, 24, "p6"));
			case "BBI" -> new BBIIndicator(cfg.toBuilder().indicatorName(displayName).build(),
					intParam(params, 3, "p1"), intParam(params, 6, "p2"), intParam(params, 12, "p3"), intParam(params, 24, "p4"));
			case "BIAS" -> new BIASIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 6, "period", "p1"));
			case "SAR" -> new SARIndicator(cfg.toBuilder().indicatorName(displayName).lineStyle(LineStyle.DOTS).build(),
					doubleParam(params, 2, "startAf", "p1") / 100, doubleParam(params, 2, "step", "p2") / 100,
					doubleParam(params, 20, "maxAf", "p3") / 100);
			case "SP" -> new SettlePriceIndicator(cfg.toBuilder().indicatorName(displayName).build());
			case "WR" -> new WRIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 6, "period", "p1"));
			case "CCI" -> new CCIIndicator(cfg.toBuilder().indicatorName(displayName).build(), intParam(params, 20, "period", "p1"));
			case "MTM" -> new MTMIndicator(cfg, intParam(params, 12, "period", "p1"), intParam(params, 6, "maPeriod", "p2"));
			case "PSY" -> new PSYIndicator(cfg, intParam(params, 12, "period", "p1"), intParam(params, 6, "maPeriod", "p2"));
			case "ROC" -> new ROCIndicator(cfg, intParam(params, 12, "period", "p1"), intParam(params, 6, "maPeriod", "p2"));
			case "OBV" -> new OBVIndicator(cfg, intParam(params, 30, "maPeriod", "p1"));
			case "DMA" -> new DMAIndicator(cfg, intParam(params, 10, "short", "p1"),
					intParam(params, 50, "long", "p2"), intParam(params, 10, "mid", "p3"));
			case "DMI" -> new DMIIndicator(cfg, intParam(params, 14, "period", "p1"), intParam(params, 6, "adxrPeriod", "p2"));
			default -> {
				log.warn("不支持的指标类型[{}]，已跳过重算", spec.type());
				yield null;
			}
		};
		if(indicator == null) {
			return List.of();
		}
		// 多值指标的组名由指标自身声明（groupName），单值指标用带参数的显示名（如 MA20）
		final List<Indicator> lines;
		final String group;
		if(indicator instanceof MultiIndicator multi) {
			lines = multi.lines();
			group = multi.groupName();
		} else {
			lines = List.of((Indicator) indicator);
			group = displayName;
		}
		// 依赖先行更新（与 IndicatorValueUpdateHelper 的递归逻辑一致），每根K线按指标线自身的值类型取价
		List<Indicator> all = flatten(lines);
		for(Bar bar : bars) {
			all.forEach(ind -> ind.update(
					Num.of(ind.getConfiguration().valueType().resolve(bar), bar.actionTimestamp(), bar.unstable())));
		}
		// 一条线一个 IndicatorVO（多线指标以 group 聚合），数值序列天然稀疏（NaN 不下发）。
		// 线名、线型与主副图归属一律由指标线自描述（Configuration + placement()），不再按类型硬编码
		List<IndicatorVO> result = new ArrayList<>();
		for(Indicator line : lines) {
			result.add(new IndicatorVO(IndicatorMetadata.builder()
					.name(line.getConfiguration().indicatorName())
					.style(line.getConfiguration().lineStyle())
					.group(group)
					.placement(line.placement())
					.type(IndicatorType.CONTINUOUS)
					.specType(type)
					.build(),
					line.getData().stream()
							.filter(num -> !num.isNaN())
							.filter(num -> visibleFrom == null || num.timestamp() >= visibleFrom)
							.map(TimeSeriesValue::new)
							.sorted()
							.toList()));
		}
		return result;
	}

	/** VOL/OI 等纯字段映射指标：一条线，数值直接取自K线（可见窗口之前的暖机K线不下发） */
	private IndicatorVO directLine(List<Bar> bars, String type, String lineName, LineStyle style, IndicatorPlacement placement,
			java.util.function.ToDoubleFunction<Bar> extractor, Long visibleFrom) {
		return new IndicatorVO(IndicatorMetadata.builder()
				.name(lineName)
				.style(style)
				.group(type)
				.placement(placement)
				.type(IndicatorType.CONTINUOUS)
				.specType(type)
				.build(),
				bars.stream()
						.filter(bar -> visibleFrom == null || bar.actionTimestamp() >= visibleFrom)
						.map(bar -> new TimeSeriesValue(extractor.applyAsDouble(bar), bar.actionTimestamp()))
						.toList());
	}

	/** 指标的显示组名：单线指标带参数（如 MA20、RSI14），多线指标用类型名（如 MACD、BOLL） */
	private static String displayName(String type, Map<String, Object> params) {
		return switch(type) {
			case "MA", "EMA", "RSI", "WR", "BIAS", "CCI" -> type + intParam(params, defaultPeriodOf(type), "period", "p1");
			case "SMA" -> type + intParam(params, 20, "period", "p1");
			case "ZIGZAG" -> type + intParam(params, 1, "depth", "p1");
			default -> type;
		};
	}

	/** 各类指标主周期的缺省值（仅用于序列命名与实际计算口径一致） */
	private static int defaultPeriodOf(String type) {
		return switch(type) {
			case "RSI" -> 14;
			case "KD", "KDJ" -> 9;
			case "WR", "BIAS" -> 6;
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
