package org.dromara.northstar.indicator.trend;

import java.util.List;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.constant.LineStyle;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.AbstractMultiIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.helper.DiffIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.springframework.util.Assert;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;

/**
 * MACD指标
 * 算法：
 * DIFF : EMA(CLOSE,SHORT) - EMA(CLOSE,LONG);//短周期与长周期的收盘价的指数平滑移动平均值做差。
 * DEA  : EMA(DIFF,M);//DIFF的M个周期指数平滑移动平均
 * MACD : (DIFF - DEA) * 2
 * 
 * MACD是一个多值指标，MACD值本身是指MACD柱，但在同一周期下还存在dea与diff值。
 * 本案例展示了如何管理dea与diff两个辅助值
 * 
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "MACD", defaultParams = {12, 26, 9})
public class MACDIndicator extends AbstractMultiIndicator implements MultiIndicator{
	
	public static final String MACD = "MACD";
	public static final String DIF = "DIF";
	public static final String DEA = "DEA";
	
	private Indicator diffLine;
	private Indicator deaLine;
	private Indicator macd;

	/**
	 * 求默认的MACD值
	 * @param contract
	 * @param timeFrame
	 * @param shortBarCount
	 * @param longBarCount
	 * @param signalBarCount
	 */
	public MACDIndicator(Contract contract, Interval timeFrame, int shortBarCount, int longBarCount, int signalBarCount) {
		this(Configuration.builder().indicatorName(MACD).contract(contract).interval(timeFrame).build(), shortBarCount, longBarCount, signalBarCount);
	}

	public MACDIndicator(Configuration base, int shortBarCount, int longBarCount, int signalBarCount) {
		super(base);
		Assert.isTrue(shortBarCount < longBarCount, "长短周期设置不正确");
		Indicator shortTermLine = new EMAIndicator(base.toBuilder().indicatorName("MACD_fast").visible(false).build(), shortBarCount);
		Indicator longTermLine = new EMAIndicator(base.toBuilder().indicatorName("MACD_slow").visible(false).build(), longBarCount);

		diffLine = new DiffIndicator(base.toBuilder().indicatorName("DIFF").build(), shortTermLine, longTermLine).withPlacement(IndicatorPlacement.SUB);
		deaLine = new EMAIndicator(base.toBuilder().indicatorName(DEA).build(), diffLine, signalBarCount).withPlacement(IndicatorPlacement.SUB);
		macd = new MACD(base.toBuilder().lineStyle(LineStyle.ZERO_BASED_BARS).build(), diffLine, deaLine).withPlacement(IndicatorPlacement.SUB);
	}
	
	@Override
	public List<Indicator> dependencies() {
		return List.of(deaLine);	
	}
	
	@Override
	public List<Indicator> lines() {
		return List.of(diffLine, deaLine, macd);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case DIF -> diffLine;
			case DEA -> deaLine;
			case MACD -> macd;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return diffLine.isReady() && deaLine.isReady();
	}

	@Override
	public String groupName() {
		return MACD;
	}
	
	private static class MACD extends AbstractIndicator implements Indicator {
		
		private Indicator dif;
		private Indicator dea;

		protected MACD(Configuration cfg, Indicator dif, Indicator dea) {
			super(cfg);
			this.dif = dif;
			this.dea = dea;
		}

		@Override
		protected Num evaluate(Num num) {
			double val = (dif.value(0) - dea.value(0)) * 2 ;
			return Num.of(val, num.timestamp(), num.unstable());
		}
		
	}
}
