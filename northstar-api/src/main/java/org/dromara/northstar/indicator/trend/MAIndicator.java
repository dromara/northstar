package org.dromara.northstar.indicator.trend;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.model.RingArray;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * MA算术平均线
 * 默认在窗口未满时按已有样本取均值（尽早输出）；若构造时指定 fullWindowOnly，
 * 则在样本窗口攒满前不输出（与主流图表软件的均线口径一致）
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "MA", defaultParams = {20})
public class MAIndicator extends AbstractIndicator implements Indicator {

	private RingArray<Num> sample;
	
	private double sum;
	
	private Indicator srcIndicator;
	
	private boolean fullWindowOnly;
	
	public MAIndicator(Contract c, Interval interval, int barCount) {
		this(Configuration.builder().indicatorName("MA"+barCount).contract(c).interval(interval).build(), barCount);
	}
	
	public MAIndicator(Configuration cfg, int barCount) {
		super(cfg);
		sample = new RingArray<>(barCount);
	}
	
	public MAIndicator(Configuration cfg, Indicator srcIndicator, int barCount) {
		this(cfg, barCount);
		this.srcIndicator = srcIndicator;
	}
	
	/**
	 * @param fullWindowOnly	为true时，样本窗口攒满前不输出（输出NaN）
	 */
	public MAIndicator(Configuration cfg, Indicator srcIndicator, int barCount, boolean fullWindowOnly) {
		this(cfg, srcIndicator, barCount);
		this.fullWindowOnly = fullWindowOnly;
	}

	protected Num evaluate(Num num) {
		Num newVal = Objects.isNull(srcIndicator) ? num : srcIndicator.get(0);
		if(newVal.isNaN()) {
			return newVal;
		}
		sample.update(newVal, newVal.unstable()).ifPresent(val -> sum -= val.value());	// 减去旧的值
		sum += newVal.value();															// 加上新的值
		if(fullWindowOnly && sample.size() < sample.length()) {
			return Num.NaN();
		}
		return Num.of(sum / sample.size(), num.timestamp(), num.unstable());
	}
	
	@Override
	public List<Indicator> dependencies() {
		if(Objects.isNull(srcIndicator)) {
			return Collections.emptyList();
		}
		return List.of(srcIndicator);
	}
	
}
