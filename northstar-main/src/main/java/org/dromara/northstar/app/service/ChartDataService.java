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
		List<Bar> bars = marketDataService.getRangeBars(contractId, interval, start, end);
		return assemble(contractId, interval, bars, specs);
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
		List<Bar> bars = from == null || to == null
				? playbackService.getPreloadBars(contractId, interval)
				: playbackService.getRangeBars(contractId, interval, from, to);
		return assemble(contractId, interval, bars, specs);
	}

	/** 统一装配：K线转 BarVO + 指标重算为 IndicatorVO（与复盘图表同一口径） */
	private ChartVO assemble(String contractId, Interval interval, List<Bar> bars, List<IndicatorSpec> specs) {
		List<BarVO> barVOs = bars.stream()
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
		Contract contract = marketCenter.getContract(Identifier.of(contractId)).contract();
		return new ChartVO(barVOs, indicatorCalculator.calculate(contract, interval, bars, specs));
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
