package org.dromara.northstar.indicator.volatility;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.helper.IndicatorMath;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.trend.MAIndicator;

/**
 * 布林带指标
 * 
 * @author KevinHuangwl
 *
 */
public class BOLLIndicator extends AbstractIndicator implements Indicator{

	private Indicator mid;		// 中轨
	private Indicator std;		// 标准差
	private Indicator upper;		// 上轨
	private Indicator lower;		// 下轨
	
	public BOLLIndicator(Contract c, Interval interval, int barCount, double multipler) {
		this(Configuration.builder().indicatorName("BOLL").contract(c).interval(interval).group("BOLL").placement(IndicatorPlacement.MAIN).build(),
				barCount, multipler);
	}

	public BOLLIndicator(Configuration base, int barCount, double multipler) {
		super(base.toBuilder().visible(false).build());
		mid = new MAIndicator(base.toBuilder().indicatorName("MID").build(), barCount);
		std = IndicatorMath.std(base.toBuilder().indicatorName("STD").visible(false).build(), barCount);
		upper = IndicatorMath.sum(base.toBuilder().indicatorName("UPPER").build(), mid, 1, std, multipler);
		lower = IndicatorMath.diff(base.toBuilder().indicatorName("LOWER").build(), mid, 1, std, multipler);
	}
	
	@Override
	public List<Indicator> dependencies() {
		return List.of(mid, upper, lower);
	}

	/**
	 * 布林带的核心值本质上是计算标准差，其他均视为辅助值
	 * 所以此处计算的是标准差值
	 */
	@Override
	protected Num evaluate(Num num) {
		return std.get(0);
	}
	
	/**
	 * 布林带指标是一个多值指标，不能直接调用该指标方法，应该获取具有的指标线进行调用
	 */
	@Override
	public Num get(int step) {
		return Num.NaN();
	}

	public Indicator getMid() {
		return mid;
	}
	
	public Indicator getUpper() {
		return upper;
	}
	
	public Indicator getLower() {
		return lower;
	}
}
