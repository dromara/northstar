package org.dromara.northstar.indicator.volume;

import java.util.ArrayList;
import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;

/**
 * SP日结算均线
 * 每个交易日重新累计：factor = 当根K线成交量 / 当日累计成交量；
 * SP = factor * 重心价 + (1 - factor) * 前SP，其中重心价 = (2*CLOSE + HIGH + LOW) / 4
 * 与监控台K线图内置SP指标口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "SP", defaultParams = {})
public class SettlePriceIndicator extends AbstractIndicator implements Indicator {

	private Indicator close;
	private Indicator high;
	private Indicator low;
	private Indicator volume;

	private List<Num> vols = new ArrayList<>();

	private long tradingDayIntFormat;

	public SettlePriceIndicator(Contract c, Interval interval) {
		this(Configuration.builder().indicatorName("SP").contract(c).interval(interval).build());
	}

	public SettlePriceIndicator(Configuration cfg) {
		super(cfg.toBuilder().valueType(ValueType.TRADE_DATE).build());	// 主输入为交易日，用于判断换日
		close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.CLOSE).visible(false).build());
		high = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.HIGH).visible(false).build());
		low = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.LOW).visible(false).build());
		volume = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.VOL_DELTA).visible(false).build());
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(close, high, low, volume);
	}

	@Override
	protected Num evaluate(Num num) {	// 入参为交易日数值
		long curTradeDate = Math.round(num.value());
		if(tradingDayIntFormat != curTradeDate) {
			tradingDayIntFormat = curTradeDate;
			vols.clear();
		}
		if(vols.isEmpty() || !get(0).unstable()) {
			vols.add(volume.get(0));
		} else {
			vols.set(vols.size() - 1, volume.get(0));
		}
		double accVol = vols.stream().mapToDouble(Num::value).sum();
		// 前一根K线的SP值：当前位若是同时间戳的不稳定值（重复更新），需回溯一位
		Num head = get(0);
		Num preSp = !head.isNaN() && head.unstable() && head.timestamp() == num.timestamp() ? get(-1) : head;
		double preVal = vols.size() == 1 || preSp.isNaN() ? 0 : preSp.value();
		double factor = accVol == 0 ? 0 : volume.value(0) / accVol;
		double gcPrice = (close.value(0) * 2 + high.value(0) + low.value(0)) / 4;
		double val = factor * gcPrice + (1 - factor) * preVal;
		return Num.of(val, num.timestamp(), num.unstable());
	}

}
