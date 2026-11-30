package org.dromara.northstar.indicator.wave;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * ZigZag Z字转向指标
 * 算法与监控台K线图内置ZigZag指标一致：先找出局部高低点（zz0），再按高低点原则反复提炼N轮（zzN），
 * 最终输出拐点价格序列（非拐点位置为NaN）
 *
 * 注意：该算法需要前瞻未来K线，属于批量计算，无法做到增量更新，因此不实现 Indicator 接口，
 * 仅适用于复盘等全量数据重算场景
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "ZIGZAG", defaultParams = {1})
public class ZigZagIndicator {

	private ZigZagIndicator() {}

	private record HL(Double high, Double low, int index) {}

	/**
	 * 批量计算ZigZag拐点序列
	 * @param bars		K线序列（升序）
	 * @param depth		提炼轮数（对应图表指标参数，默认1）
	 * @return			与K线等长的序列，拐点位置为拐点价格，其余为NaN
	 */
	public static List<Num> calc(List<Bar> bars, int depth) {
		List<HL> result = zz0(bars);
		for(int i = 0; i < depth; i++) {
			result = distinct(makeData(result));
		}
		List<Num> series = new ArrayList<>(bars.size());
		for(int i = 0; i < bars.size(); i++) {
			HL item = result.get(i);
			Double val = item.high() != null ? item.high() : item.low();
			series.add(val == null ? Num.NaN() : Num.of(val, bars.get(i).actionTimestamp()));
		}
		return series;
	}

	private static boolean isPeak(Double val, Double prevVal, Double nextVal) {
		if(prevVal == null && nextVal == null) return true;
		if(prevVal == null) return val > nextVal;
		if(nextVal == null) return val > prevVal;
		return (val > prevVal && val >= nextVal) || (val >= prevVal && val > nextVal);
	}

	private static boolean isTrough(Double val, Double prevVal, Double nextVal) {
		if(prevVal == null && nextVal == null) return true;
		if(prevVal == null) return val < nextVal;
		if(nextVal == null) return val < prevVal;
		return (val < prevVal && val <= nextVal) || (val <= prevVal && val < nextVal);
	}

	/** 完成从K线到高低点的转换 */
	private static List<HL> zz0(List<Bar> bars) {
		List<HL> rawData = new ArrayList<>(bars.size());
		for(int i = 0; i < bars.size(); i++) {
			Bar current = bars.get(i);
			Bar prev = i > 0 ? bars.get(i - 1) : null;
			Bar next = i < bars.size() - 1 ? bars.get(i + 1) : null;
			Double high = isPeak(current.highPrice(), prev == null ? null : prev.highPrice(), next == null ? null : next.highPrice())
					? current.highPrice() : null;
			Double low = isTrough(current.lowPrice(), prev == null ? null : prev.lowPrice(), next == null ? null : next.lowPrice())
					? current.lowPrice() : null;
			if(high != null && low != null) {
				// 当价格呈现多头或空头排列时，可能处于趋势中，不做高低点判断
				if(prev != null && next != null
						&& (prev.closePrice() > current.closePrice() && current.closePrice() > next.closePrice()
								|| prev.closePrice() < current.closePrice() && current.closePrice() < next.closePrice())) {
					rawData.add(new HL(null, null, i));
					continue;
				}
				// 当同时存在高低价时，判断前后高价与当前高低价距离，取距离最大的
				double prevSum = 0;
				double nextSum = 0;
				boolean decided = false;
				for(int j = 2; j < 10; j++) {
					Bar prevprev = i - j >= 0 ? bars.get(i - j) : null;
					Bar nextnext = i + j < bars.size() ? bars.get(i + j) : null;
					if(prevprev != null && prevprev.highPrice() > current.highPrice()
							|| nextnext != null && nextnext.highPrice() > current.highPrice()) {
						rawData.add(new HL(null, low, i));
						decided = true;
						break;
					}
					if(prevprev != null && prevprev.lowPrice() < current.lowPrice()
							|| nextnext != null && nextnext.lowPrice() < current.lowPrice()) {
						rawData.add(new HL(high, null, i));
						decided = true;
						break;
					}
					prevSum += prevprev == null ? 0 : prevprev.closePrice();
					nextSum += nextnext == null ? 0 : nextnext.closePrice();
				}
				if(decided) {
					continue;
				}
				// 若前后十根K线内未出现更高的高价或更低的低价，则属于插针行情，则用均价与当前高低价的距离进行判断
				double prevAvg = prevSum / 8;
				double nextAvg = nextSum / 8;
				double lowDist = Math.abs(prevAvg - current.lowPrice()) + Math.abs(nextAvg - current.lowPrice());
				double highDist = Math.abs(prevAvg - current.highPrice()) + Math.abs(nextAvg - current.highPrice());
				if(lowDist > highDist) {
					rawData.add(new HL(null, low, i));
				} else if(lowDist < highDist) {
					rawData.add(new HL(high, null, i));
				} else {
					rawData.add(new HL(null, null, i));
				}
				continue;
			}
			rawData.add(new HL(high, low, i));
		}
		return distinct(rawData);
	}

	private static HL minItem(List<HL> data) {
		HL min = data.get(0);
		for(HL cur : data) {
			if(min.low() > cur.low()) {
				min = cur;
			}
		}
		return min;
	}

	private static HL maxItem(List<HL> data) {
		HL max = data.get(0);
		for(HL cur : data) {
			if(max.high() < cur.high()) {
				max = cur;
			}
		}
		return max;
	}

	/** 完成基础数组的去重工作（例如连续多个低点，只保留最低的一个，反之亦然） */
	private static List<HL> distinct(List<HL> rawData) {
		Map<Integer, HL> distinctDataMap = new HashMap<>();
		List<HL> compactData = rawData.stream().filter(item -> item.high() != null || item.low() != null).toList();
		List<HL> sameSet = new ArrayList<>();
		for(int i = 0; i < compactData.size(); i++) {
			HL current = compactData.get(i);
			HL next = i + 1 < compactData.size() ? compactData.get(i + 1) : null;
			sameSet.add(current);
			if(current.high() != null && (next == null || next.high() == null)) {
				HL item = maxItem(sameSet);
				distinctDataMap.put(item.index(), item);
				sameSet = new ArrayList<>();
			}
			if(current.low() != null && (next == null || next.low() == null)) {
				HL item = minItem(sameSet);
				distinctDataMap.put(item.index(), item);
				sameSet = new ArrayList<>();
			}
		}
		if(!sameSet.isEmpty()) {
			HL item = sameSet.get(0).high() != null ? maxItem(sameSet) : minItem(sameSet);
			distinctDataMap.put(item.index(), item);
		}
		return rawData.stream()
				.map(item -> distinctDataMap.getOrDefault(item.index(), new HL(null, null, item.index())))
				.toList();
	}

	/** 按照高低点原则，划定高低点 */
	private static List<HL> makeData(List<HL> data) {
		List<HL> highsInRow = data.stream().filter(item -> item.high() != null).toList();
		List<HL> lowsInRow = data.stream().filter(item -> item.low() != null).toList();
		Map<Integer, HL> prevHighMap = new HashMap<>();
		Map<Integer, HL> nextHighMap = new HashMap<>();
		Map<Integer, HL> prevLowMap = new HashMap<>();
		Map<Integer, HL> nextLowMap = new HashMap<>();
		for(int i = 0; i < highsInRow.size(); i++) {
			if(i > 0) prevHighMap.put(highsInRow.get(i).index(), highsInRow.get(i - 1));
			if(i < highsInRow.size() - 1) nextHighMap.put(highsInRow.get(i).index(), highsInRow.get(i + 1));
		}
		for(int i = 0; i < lowsInRow.size(); i++) {
			if(i > 0) prevLowMap.put(lowsInRow.get(i).index(), lowsInRow.get(i - 1));
			if(i < lowsInRow.size() - 1) nextLowMap.put(lowsInRow.get(i).index(), lowsInRow.get(i + 1));
		}
		List<HL> result = new ArrayList<>(data.size());
		for(HL item : data) {
			Double high = null;
			Double low = null;
			if(item.high() != null) {
				HL prev = prevHighMap.get(item.index());
				HL next = nextHighMap.get(item.index());
				if(isPeak(item.high(), prev == null ? null : prev.high(), next == null ? null : next.high())) {
					high = item.high();
				}
			}
			if(item.low() != null) {
				HL prev = prevLowMap.get(item.index());
				HL next = nextLowMap.get(item.index());
				if(isTrough(item.low(), prev == null ? null : prev.low(), next == null ? null : next.low())) {
					low = item.low();
				}
			}
			result.add(new HL(high, low, item.index()));
		}
		return result;
	}

}
