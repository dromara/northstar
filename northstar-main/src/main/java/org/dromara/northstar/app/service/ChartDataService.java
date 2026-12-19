package org.dromara.northstar.app.service;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.dromara.northstar.common.constant.DateTimeConstant;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.ChartVO;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.dromara.northstar.review.IndicatorSeriesCalculator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import com.alibaba.fastjson2.JSON;

/**
 * 图表数据服务：按合约 + 周期 + 时间窗取K线，并按指标规格在服务端重算指标序列，
 * 统一装配为 {@link ChartVO}（与交易复盘同一口径），供多图同列等实时图表透传渲染。
 */
@Service
public class ChartDataService {

	@Autowired
	private MarketDataService marketDataService;

	@Autowired
	private PlaybackService playbackService;

	@Autowired
	private MarketCenter marketCenter;

	@Autowired
	private IndicatorSeriesCalculator indicatorCalculator;

	/**
	 * 实时渠道的图表数据（K线 + 服务端重算的指标序列）
	 * 指标重算在请求窗口之前额外加载一段暖机K线（见 {@link IndicatorSeriesCalculator#WARMUP_BARS}）参与计算但不下发，
	 * 避免窗口首根K线恰好成为EMA类指标播种点（如跨周末窗口样本过少），导致DIF/DEA归零爬坡的假象
	 * @param contractId	合约
	 * @param interval		K线周期
	 * @param fromTime		起始时间戳（可空，缺省按周期回溯约300根）
	 * @param toTime		截止时间戳（可空，缺省当前时刻）
	 * @param specs			指标规格清单（可空）
	 */
	public ChartVO chart(String contractId, Interval interval, Long fromTime, Long toTime, List<IndicatorSpec> specs) {
		Assert.hasText(contractId, "合约ID不能为空");
		Assert.notNull(interval, "K线周期不能为空");
		long end = toTime == null ? System.currentTimeMillis() : toTime;
		long start = fromTime == null
				? end - Math.max(TimeUnit.DAYS.toMillis(1), TimeUnit.MINUTES.toMillis(interval.getMinutes() * 300L))
				: fromTime;
		List<Bar> bars = marketDataService.getRangeBars(contractId, interval, start - warmupMillis(interval), end);
		return assemble(contractId, interval, start, bars, specs);
	}

	/**
	 * 回放渠道的图表数据（K线 + 服务端重算的指标序列）
	 * @param contractId	合约
	 * @param interval		K线周期
	 * @param from			起始时间戳（可空，与 to 同时为空时取预加载数据）
	 * @param to			截止时间戳（可空）
	 * @param specs			指标规格清单（可空）
	 */
	public ChartVO playbackChart(String contractId, Interval interval, Long from, Long to, List<IndicatorSpec> specs) {
		Assert.hasText(contractId, "合约ID不能为空");
		Assert.notNull(interval, "K线周期不能为空");
		if(from == null || to == null) {
			List<Bar> bars = playbackService.getPreloadBars(contractId, interval);
			return assemble(contractId, interval, null, bars, specs);
		}
		List<Bar> bars = playbackService.getRangeBars(contractId, interval, from - warmupMillis(interval), to);
		return assemble(contractId, interval, from, bars, specs);
	}

	/** 统一装配：K线转 BarVO（裁剪到可见窗口）+ 指标重算为 IndicatorVO（暖机段只算不出，与复盘图表同一口径） */
	private ChartVO assemble(String contractId, Interval interval, Long visibleFrom, List<Bar> bars, List<IndicatorSpec> specs) {
		List<Bar> displayBars = bars.stream()
				.filter(bar -> visibleFrom == null || bar.actionTimestamp() > visibleFrom)
				.toList();
		List<BarVO> barVOs = displayBars.stream()
				.map(bar -> BarVO.builder()
						.timestamp(bar.actionTimestamp())
						.open(bar.openPrice())
						.high(bar.highPrice())
						.low(bar.lowPrice())
						.close(bar.closePrice())
						.volume(bar.volumeDelta())
						.turnover(bar.turnoverDelta())
						.oi(bar.openInterest())
						.tradingDay(bar.tradingDay() == null ? null : bar.tradingDay().format(DateTimeConstant.D_FORMAT_INT_FORMATTER))
						.interval(interval.getAlias())
						.build())
				.toList();
		if (displayBars.isEmpty()) {
			return new ChartVO(barVOs, List.of());
		}
		Contract contract = marketCenter.getContract(Identifier.of(contractId)).contract();
		long indicatorCutoff = displayBars.getFirst().actionTimestamp();
		return new ChartVO(barVOs, indicatorCalculator.calculate(contract, interval, bars, specs, indicatorCutoff));
	}

	/** 指标暖机窗口：至少4天（覆盖周末）或约 {@value IndicatorSeriesCalculator#WARMUP_BARS} 根K线，取较大者 */
	private static long warmupMillis(Interval interval) {
		return Math.max(TimeUnit.DAYS.toMillis(4), TimeUnit.MINUTES.toMillis(interval.getMinutes() * IndicatorSeriesCalculator.WARMUP_BARS));
	}

	/**
	 * 解析指标规格参数（IndicatorSpec 的 JSON 数组字符串，空串按空清单处理）
	 */
	public static List<IndicatorSpec> parseSpecs(String indicators) {
		try {
			return indicators == null || indicators.isBlank()
					? List.of()
					: JSON.parseArray(indicators, IndicatorSpec.class);
		} catch (Exception e) {
			throw new IllegalArgumentException("指标规格参数不是合法的 JSON 数组");
		}
	}
}
