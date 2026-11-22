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
import org.dromara.northstar.indicator.trend.BBIIndicator;
import org.dromara.northstar.indicator.trend.BIASIndicator;
import org.dromara.northstar.indicator.trend.DMAIndicator;
import org.dromara.northstar.indicator.trend.EMAIndicator;
import org.dromara.northstar.indicator.trend.MACDIndicator;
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
	 * 计算指标序列
	 * @param contract	合约
	 * @param interval	K线周期
	 * @param bars		K线序列（升序）
	 * @param specs		指标规格清单
	 * @return			各指标线的数值序列（一条线一个 {@link IndicatorVO}，多线指标以 group 聚合；不支持的指标类型跳过并告警）
	 */
	public List<IndicatorVO> calculate(Contract contract, Interval interval, List<Bar> bars, List<IndicatorSpec> specs) {
		if(specs == null || specs.isEmpty() || bars.isEmpty()) {
			return List.of();
		}
		List<IndicatorVO> result = new ArrayList<>();
		for(IndicatorSpec spec : specs) {
			try {
				result.addAll(calculateOne(contract, interval, bars, spec));
			} catch (Exception e) {
				log.warn("指标[{}]重算失败，已跳过：{}", spec.type(), e.getMessage());
			}
		}
		return result;
	}

	private List<IndicatorVO> calculateOne(Contract contract, Interval interval, List<Bar> bars, IndicatorSpec spec) {
		Map<String, Object> params = spec.params() == null ? Map.of() : spec.params();
		String type = spec.type() == null ? "" : spec.type().trim().toUpperCase();
		// VOL/OI 不涉及指标框架，直接映射K线字段
		if("VOL".equals(type)) {
			return List.of(directLine(bars, type, type, LineStyle.BARS, IndicatorPlacement.SUB, Bar::volumeDelta));
		}
		if("OI".equals(type)) {
			return List.of(directLine(bars, type, type, LineStyle.LINES, IndicatorPlacement.SUB, bar -> (double) bar.openInterest()));
		}
		// ZIGZAG 需要前瞻未来K线，属于批量算法，不走指标框架的增量更新
		if("ZIGZAG".equals(type)) {
			int depth = intParam(params, 1, "depth", "p1");
			List<TimeSeriesValue> series = ZigZagIndicator.calc(bars, depth).stream()
					.filter(num -> !num.isNaN())
					.map(TimeSeriesValue::new)
					.sorted()
					.toList();
			return List.of(new IndicatorVO(IndicatorMetadata.builder()
					.name(type)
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
		String group = displayName(type, params);
		Configuration base = cfg.toBuilder().group(group).placement(placementOf(type)).build();
		List<Indicator> lines = switch(type) {
			case "MA" -> List.of(new MAIndicator(cfg.toBuilder().indicatorName(group).build(), intParam(params, 20, "period", "p1")));
			case "EMA" -> List.of(new EMAIndicator(cfg.toBuilder().indicatorName(group).build(), intParam(params, 20, "period", "p1")));
			case "SMA" -> List.of(new SMAIndicator(cfg.toBuilder().indicatorName(group).build(), intParam(params, 20, "period", "p1"), intParam(params, 1, "weight", "p2")));
			case "RSI" -> List.of(new RSIIndicator(cfg.toBuilder().indicatorName(group).placement(IndicatorPlacement.SUB).build(),
					intParam(params, 14, "period", "p1")));
			case "KD", "KDJ" -> {
				KDIndicator kd = new KDIndicator(base.toBuilder().indicatorName("KD").build(),
						intParam(params, 9, "period", "p1"), intParam(params, 3, "m1", "p2"), intParam(params, 3, "m2", "p3"));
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
				BOLLIndicator boll = new BOLLIndicator(base.toBuilder().indicatorName("BOLL").build(),
						intParam(params, 20, "period", "p1"), doubleParam(params, 2, "multiplier", "p2"));
				yield List.of(boll.getMid(), boll.getUpper(), boll.getLower());
			}
			case "PBX" -> {
				PBXIndicator pbx = new PBXIndicator(base.toBuilder().indicatorName("PBX").build(),
						intParam(params, 4, "p1"), intParam(params, 6, "p2"), intParam(params, 9, "p3"),
						intParam(params, 13, "p4"), intParam(params, 18, "p5"), intParam(params, 24, "p6"));
				yield List.of(pbx.getPb1(), pbx.getPb2(), pbx.getPb3(), pbx.getPb4(), pbx.getPb5(), pbx.getPb6());
			}
			case "BBI" -> List.of(new BBIIndicator(cfg.toBuilder().indicatorName(group).placement(IndicatorPlacement.MAIN).build(),
					intParam(params, 3, "p1"), intParam(params, 6, "p2"), intParam(params, 12, "p3"), intParam(params, 24, "p4")));
			case "BIAS" -> List.of(new BIASIndicator(cfg.toBuilder().indicatorName(group).placement(IndicatorPlacement.SUB).build(),
					intParam(params, 6, "period", "p1")));
			case "SAR" -> List.of(new SARIndicator(cfg.toBuilder().indicatorName(group).lineStyle(LineStyle.DOTS).placement(IndicatorPlacement.MAIN).build(),
					doubleParam(params, 2, "startAf", "p1") / 100, doubleParam(params, 2, "step", "p2") / 100,
					doubleParam(params, 20, "maxAf", "p3") / 100));
			case "SP" -> List.of(new SettlePriceIndicator(cfg.toBuilder().indicatorName(group).placement(IndicatorPlacement.MAIN).build()));
			case "WR" -> List.of(new WRIndicator(cfg.toBuilder().indicatorName(group).placement(IndicatorPlacement.SUB).build(),
					intParam(params, 6, "period", "p1")));
			case "CCI" -> List.of(new CCIIndicator(cfg.toBuilder().indicatorName(group).placement(IndicatorPlacement.SUB).build(),
					intParam(params, 20, "period", "p1")));
			case "MTM" -> {
				MTMIndicator mtm = new MTMIndicator(base, intParam(params, 12, "period", "p1"), intParam(params, 6, "maPeriod", "p2"));
				yield List.of(mtm.getMtm(), mtm.getMaMtm());
			}
			case "PSY" -> {
				PSYIndicator psy = new PSYIndicator(base, intParam(params, 12, "period", "p1"), intParam(params, 6, "maPeriod", "p2"));
				yield List.of(psy.getPsy(), psy.getMaPsy());
			}
			case "ROC" -> {
				ROCIndicator roc = new ROCIndicator(base, intParam(params, 12, "period", "p1"), intParam(params, 6, "maPeriod", "p2"));
				yield List.of(roc.getRoc(), roc.getMaRoc());
			}
			case "OBV" -> {
				OBVIndicator obv = new OBVIndicator(base, intParam(params, 30, "maPeriod", "p1"));
				yield List.of(obv.getObv(), obv.getMaObv());
			}
			case "DMA" -> {
				DMAIndicator dma = new DMAIndicator(base, intParam(params, 10, "short", "p1"),
						intParam(params, 50, "long", "p2"), intParam(params, 10, "mid", "p3"));
				yield List.of(dma.getDma(), dma.getAma());
			}
			case "DMI" -> {
				DMIIndicator dmi = new DMIIndicator(base, intParam(params, 14, "period", "p1"), intParam(params, 6, "adxrPeriod", "p2"));
				yield List.of(dmi.getPdi(), dmi.getMdi(), dmi.getAdx(), dmi.getAdxr());
			}
			default -> {
				log.warn("不支持的指标类型[{}]，已跳过重算", spec.type());
				yield null;
			}
		};
		if(lines == null) {
			return List.of();
		}
		// 依赖先行更新（与 IndicatorValueUpdateHelper 的递归逻辑一致），每根K线按指标线自身的值类型取价
		List<Indicator> all = flatten(lines);
		for(Bar bar : bars) {
			all.forEach(indicator -> indicator.update(
					Num.of(indicator.getConfiguration().valueType().resolve(bar), bar.actionTimestamp(), bar.unstable())));
		}
		// 一条线一个 IndicatorVO（多线指标以 group 聚合），数值序列天然稀疏（NaN 不下发）
		List<IndicatorVO> result = new ArrayList<>();
		for(int i = 0; i < lines.size(); i++) {
			Indicator line = lines.get(i);
			String lineName = lineNameOf(type, group, i, lines);
			result.add(new IndicatorVO(IndicatorMetadata.builder()
					.name(lineName)
					.style(lineStyleOf(type, line, lines))
					.group(group)
					.placement(placementOf(type))
					.type(IndicatorType.CONTINUOUS)
					.specType(type)
					.build(),
					line.getData().stream()
							.filter(num -> !num.isNaN())
							.map(TimeSeriesValue::new)
							.sorted()
							.toList()));
		}
		return result;
	}

	/** 指标线显示名：单线指标用组名（如 MA20），多线指标按固定顺序命名（DIFF/DEA/MACD 等） */
	private static String lineNameOf(String type, String group, int index, List<Indicator> lines) {
		if(lines.size() == 1) {
			return group;
		}
		String[] names = switch(type) {
			case "MACD" -> new String[] {"DIFF", "DEA", "MACD"};
			case "KD", "KDJ" -> new String[] {"K", "D"};
			case "BOLL" -> new String[] {"MID", "UPPER", "LOWER"};
			case "PBX" -> new String[] {"PB1", "PB2", "PB3", "PB4", "PB5", "PB6"};
			case "MTM" -> new String[] {"MTM", "MAMTM"};
			case "PSY" -> new String[] {"PSY", "MAPSY"};
			case "ROC" -> new String[] {"ROC", "MAROC"};
			case "OBV" -> new String[] {"OBV", "MAOBV"};
			case "DMA" -> new String[] {"DMA", "AMA"};
			case "DMI" -> new String[] {"PDI", "MDI", "ADX", "ADXR"};
			default -> new String[0];
		};
		return index < names.length ? names[index] : lines.get(index).getConfiguration().indicatorName();
	}

	/** VOL/OI 等纯字段映射指标：一条线，数值直接取自K线 */
	private IndicatorVO directLine(List<Bar> bars, String type, String lineName, LineStyle style, IndicatorPlacement placement,
			java.util.function.ToDoubleFunction<Bar> extractor) {
		return new IndicatorVO(IndicatorMetadata.builder()
				.name(lineName)
				.style(style)
				.group(type)
				.placement(placement)
				.type(IndicatorType.CONTINUOUS)
				.specType(type)
				.build(),
				bars.stream()
						.map(bar -> new TimeSeriesValue(extractor.applyAsDouble(bar), bar.actionTimestamp()))
						.toList());
	}

	/** 指标的显示组名：单线指标带参数（如 MA20、RSI14），多线指标用类型名（如 MACD、BOLL） */
	private static String displayName(String type, Map<String, Object> params) {
		return switch(type) {
			case "MA", "EMA", "RSI", "WR", "BIAS", "CCI" -> type + intParam(params, defaultPeriodOf(type), "period", "p1");
			case "SMA" -> type + intParam(params, 20, "period", "p1");
			default -> type;
		};
	}

	private static LineStyle lineStyleOf(String type, Indicator line, List<Indicator> lines) {
		// MACD 柱线（多线指标的最后一根线）与 VOL 用柱线渲染，SAR 用点状线，其余折线
		if("MACD".equals(type) && lines.getLast() == line) {
			return LineStyle.ZERO_BASED_BARS;
		}
		if("SAR".equals(type)) {
			return LineStyle.DOTS;
		}
		return LineStyle.LINES;
	}

	/** 指标主副图归属：价格叠加类在主图，其余在副图 */
	private static IndicatorPlacement placementOf(String type) {
		return switch(type) {
			case "MA", "EMA", "SMA", "BOLL", "PBX", "SP", "ZIGZAG", "SAR", "BBI" -> IndicatorPlacement.MAIN;
			default -> IndicatorPlacement.SUB;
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
