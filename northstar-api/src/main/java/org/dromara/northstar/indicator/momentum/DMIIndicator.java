package org.dromara.northstar.indicator.momentum;

import java.util.List;
import java.util.function.Supplier;

import org.dromara.northstar.common.constant.IndicatorPlacement;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.AbstractIndicator;
import org.dromara.northstar.indicator.AbstractMultiIndicator;
import org.dromara.northstar.indicator.Indicator;
import org.dromara.northstar.indicator.MultiIndicator;
import org.dromara.northstar.indicator.constant.ValueType;
import org.dromara.northstar.indicator.helper.SimpleValueIndicator;
import org.dromara.northstar.indicator.model.Configuration;
import org.dromara.northstar.indicator.model.Num;
import org.dromara.northstar.indicator.model.RingArray;
import org.dromara.northstar.indicator.meta.ChartIndicatorType;


/**
 * DMI动向指标
 * 公式：MTR = Wilder平滑(MAX(MAX(HIGH-LOW,ABS(HIGH-REF(CLOSE,1))),ABS(REF(CLOSE,1)-LOW)),N)
 * HD = HIGH-REF(HIGH,1)；LD = REF(LOW,1)-LOW
 * DMP = Wilder平滑(IF(HD>0且HD>LD,HD,0),N)；DMM = Wilder平滑(IF(LD>0且LD>HD,LD,0),N)
 * PDI = DMP*100/MTR；MDI = DMM*100/MTR
 * DX = ABS(MDI-PDI)/(MDI+PDI)*100；ADX = Wilder平滑(DX,N)；ADXR = (REF(ADX,M-1)+ADX)/2
 * 平滑初值取首个完整窗口的累加和，与KLineCharts口径一致
 * @author KevinHuangwl
 *
 */
@ChartIndicatorType(type = "DMI", defaultParams = {14, 6})
public class DMIIndicator extends AbstractMultiIndicator implements MultiIndicator {

	public static final String PDI = "PDI";
	public static final String MDI = "MDI";
	public static final String ADX = "ADX";
	public static final String ADXR = "ADXR";

	private DmiCore core;
	private Indicator pdi;
	private Indicator mdi;
	private Indicator adx;
	private Indicator adxr;

	public DMIIndicator(Contract c, Interval interval, int diPeriod, int adxrPeriod) {
		this(Configuration.builder().indicatorName("DMI").contract(c).interval(interval).build(), diPeriod, adxrPeriod);
	}

	public DMIIndicator(Configuration base, int diPeriod, int adxrPeriod) {
		super(base);
		core = new DmiCore(base.toBuilder().visible(false).build(), diPeriod, adxrPeriod);
		pdi = new DmiLine(base.toBuilder().indicatorName(PDI).build(), () -> core.curPdi).withPlacement(IndicatorPlacement.SUB);
		mdi = new DmiLine(base.toBuilder().indicatorName(MDI).build(), () -> core.curMdi).withPlacement(IndicatorPlacement.SUB);
		adx = new DmiLine(base.toBuilder().indicatorName(ADX).build(), () -> core.curAdx).withPlacement(IndicatorPlacement.SUB);
		adxr = new AdxrLine(base.toBuilder().indicatorName(ADXR).build(), adxrPeriod).withPlacement(IndicatorPlacement.SUB);
	}

	@Override
	public List<Indicator> dependencies() {
		return List.of(pdi, mdi, adxr);
	}

	@Override
	public List<Indicator> lines() {
		return List.of(pdi, mdi, adx, adxr);
	}

	@Override
	public Indicator get(String name) {
		return switch(name) {
			case PDI -> pdi;
			case MDI -> mdi;
			case ADX -> adx;
			case ADXR -> adxr;
			default -> throw new IllegalArgumentException("没有指标线：" + name);
		};
	}

	@Override
	public boolean isReady() {
		return lines().stream().allMatch(Indicator::isReady);
	}

	@Override
	public String groupName() {
		return "DMI";
	}

	/**
	 * DMI计算内核：维护Wilder平滑状态并产出 PDI/MDI/ADX 当前值（本体不显示）
	 */
	private class DmiCore extends AbstractIndicator implements Indicator {

		private Indicator high;
		private Indicator low;
		private Indicator close;

		private int diPeriod;

		private RingArray<Num> trWindow;	// 平滑播种窗口
		private RingArray<Num> dmpWindow;
		private RingArray<Num> dmmWindow;
		private RingArray<Num> dxWindow;
		private RingArray<Num> mtrRing;	// 平滑值历史（用于递推）
		private RingArray<Num> dmpRing;
		private RingArray<Num> dmmRing;
		private RingArray<Num> adxRing;

		private long lastTimestamp = -1;
		private int barIndex = -1;

		private double curPdi = Double.NaN;
		private double curMdi = Double.NaN;
		private double curAdx = Double.NaN;

		protected DmiCore(Configuration cfg, int diPeriod, int adxrPeriod) {
			super(cfg);
			this.diPeriod = diPeriod;
			high = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.HIGH).visible(false).build());
			low = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.LOW).visible(false).build());
			close = new SimpleValueIndicator(cfg.toBuilder().cacheLength(2).valueType(ValueType.CLOSE).visible(false).build());
			trWindow = new RingArray<>(diPeriod);
			dmpWindow = new RingArray<>(diPeriod);
			dmmWindow = new RingArray<>(diPeriod);
			dxWindow = new RingArray<>(diPeriod);
			mtrRing = new RingArray<>(2);
			dmpRing = new RingArray<>(2);
			dmmRing = new RingArray<>(2);
			adxRing = new RingArray<>(2);
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(high, low, close);
		}

		@Override
		protected Num evaluate(Num num) {
			if(num.timestamp() != lastTimestamp) {
				barIndex++;
				lastTimestamp = num.timestamp();
			}
			double h = high.value(0);
			double l = low.value(0);
			double preClose = close.get(-1).isNaN() ? close.value(0) : close.value(-1);
			double preHigh = high.get(-1).isNaN() ? h : high.value(-1);
			double preLow = low.get(-1).isNaN() ? l : low.value(-1);

			double tr = Math.max(Math.max(h - l, Math.abs(h - preClose)), Math.abs(preClose - l));
			double hd = h - preHigh;
			double ld = preLow - l;
			double pdm = hd > 0 && hd > ld ? hd : 0;
			double mdm = ld > 0 && ld > hd ? ld : 0;
			trWindow.update(Num.of(tr, num.timestamp(), num.unstable()), num.unstable());
			dmpWindow.update(Num.of(pdm, num.timestamp(), num.unstable()), num.unstable());
			dmmWindow.update(Num.of(mdm, num.timestamp(), num.unstable()), num.unstable());

			curPdi = Double.NaN;
			curMdi = Double.NaN;
			curAdx = Double.NaN;
			if(barIndex >= diPeriod - 1) {
				double mtr;
				double dmp;
				double dmm;
				if(barIndex == diPeriod - 1) {
					mtr = sum(trWindow);
					dmp = sum(dmpWindow);
					dmm = sum(dmmWindow);
				} else {
					mtr = wilderNext(mtrRing, tr);
					dmp = wilderNext(dmpRing, pdm);
					dmm = wilderNext(dmmRing, mdm);
				}
				mtrRing.update(Num.of(mtr, num.timestamp(), num.unstable()), num.unstable());
				dmpRing.update(Num.of(dmp, num.timestamp(), num.unstable()), num.unstable());
				dmmRing.update(Num.of(dmm, num.timestamp(), num.unstable()), num.unstable());
				curPdi = mtr == 0 ? 0 : dmp * 100 / mtr;
				curMdi = mtr == 0 ? 0 : dmm * 100 / mtr;
				double dx = curMdi + curPdi == 0 ? 0 : Math.abs(curMdi - curPdi) / (curMdi + curPdi) * 100;
				dxWindow.update(Num.of(dx, num.timestamp(), num.unstable()), num.unstable());
				if(barIndex == diPeriod * 2 - 2) {
					curAdx = sum(dxWindow) / diPeriod;
				} else if(barIndex > diPeriod * 2 - 2) {
					double prev = prevStable(adxRing);
					curAdx = (prev * (diPeriod - 1) + dx) / diPeriod;
				}
				if(!Double.isNaN(curAdx)) {
					adxRing.update(Num.of(curAdx, num.timestamp(), num.unstable()), num.unstable());
				}
			}
			return Num.NaN();	// 内核不存值，取值通过各指标线
		}

		private double wilderNext(RingArray<Num> ring, double curVal) {
			double prev = prevStable(ring);
			return prev - prev / diPeriod + curVal;
		}

		/** 取平滑历史中的上一个确定值（当前位是不稳定值时回溯一位） */
		private double prevStable(RingArray<Num> ring) {
			Num head = ring.get();
			if(head != null && head.unstable()) {
				return ring.get(-1).value();
			}
			return head.value();
		}
	}

	private static double sum(RingArray<Num> ring) {
		return ring.toList().stream().mapToDouble(Num::value).sum();
	}

	/**
	 * DMI指标线：读取内核计算出的当前值
	 */
	private class DmiLine extends AbstractIndicator implements Indicator {

		private Supplier<Double> reader;

		public DmiLine(Configuration cfg, Supplier<Double> reader) {
			super(cfg);
			this.reader = reader;
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(core);
		}

		@Override
		protected Num evaluate(Num num) {
			double val = reader.get();
			return Double.isNaN(val) ? Num.NaN() : Num.of(val, num.timestamp(), num.unstable());
		}
	}

	/**
	 * ADXR线：ADX的M周期首尾均值，ADX攒满M个值前不输出
	 */
	private class AdxrLine extends AbstractIndicator implements Indicator {

		private int adxrPeriod;

		public AdxrLine(Configuration cfg, int adxrPeriod) {
			super(cfg);
			this.adxrPeriod = adxrPeriod;
		}

		@Override
		public List<Indicator> dependencies() {
			return List.of(adx);
		}

		@Override
		protected Num evaluate(Num num) {
			if(adx.getData().size() < adxrPeriod) {
				return Num.NaN();
			}
			return Num.of((adx.value(-(adxrPeriod - 1)) + adx.value(0)) / 2, num.timestamp(), num.unstable());
		}
	}

}
