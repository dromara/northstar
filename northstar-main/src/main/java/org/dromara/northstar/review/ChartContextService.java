package org.dromara.northstar.review;

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.dromara.northstar.app.service.MarketDataService;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.DealRecord;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Bar;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.common.model.review.ChartContextVO;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.common.model.review.SnapshotBar;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import lombok.extern.slf4j.Slf4j;
import xyz.redtorch.pb.CoreField.TradeField;

/**
 * 图表上下文服务：按回合的开/平仓时间窗，从历史行情重建 K 线序列（含持仓窗口前后上下文），
 * 并按图表偏好的指标规格重算指标序列。供前端图表复盘与大模型总结/蒸馏共用同一口径。
 * <p>
 * 取数需克服两个约束：数据服务单次请求存在返回数量上限；非连续交易市场存在长假（国内期货
 * 已知最多连续8天）。因此以开/平仓时间为锚不断前溯/后延，游标每页固定前移/后移（空页也移动），
 * 最多 {@value #MAX_PAGES} 页，凑满前置 N 根 / 后置 M 根后修剪为精确窗口。
 */
@Slf4j
@Service
public class ChartContextService {

	/** 默认持仓窗口前置K线根数 */
	public static final int DEFAULT_CONTEXT_BEFORE = 120;
	/** 默认持仓窗口后置K线根数 */
	public static final int DEFAULT_CONTEXT_AFTER = 20;
	/** 取数最大翻页数 */
	private static final int MAX_PAGES = 12;

	@Autowired
	private MarketDataService marketDataService;

	@Autowired
	private MarketCenter marketCenter;

	@Autowired
	private ReviewNoteService noteService;

	@Autowired
	private IndicatorSeriesCalculator indicatorCalculator;

	/**
	 * 指定回合的图表上下文
	 * @param accountId		账号
	 * @param openTradeId	开仓成交ID
	 * @param closeTradeId	平仓成交ID
	 * @param interval		K线周期
	 * @param specs			指标规格清单（可空）
	 * @param contextBefore	前置K线根数（<=0 取默认120）
	 * @param contextAfter	后置K线根数（<=0 取默认20）
	 * @param openTimestamp	开仓成交时间戳（可空，用于成交号重复时消歧）
	 * @param closeTimestamp	平仓成交时间戳（可空，同上）
	 */
	public ChartContextVO chartContext(String accountId, String openTradeId, String closeTradeId,
			Interval interval, List<IndicatorSpec> specs, int contextBefore, int contextAfter,
			Long openTimestamp, Long closeTimestamp) {
		Assert.notNull(interval, "K线周期不能为空");
		DealRecord deal = noteService.findDeal(accountId, openTradeId, closeTradeId, openTimestamp, closeTimestamp)
				.orElseThrow(() -> new IllegalArgumentException("找不到对应的开平仓记录，可能已被清理"));
		TradeField openTrade = deal.convertOpenTrade();
		TradeField closeTrade = deal.convertCloseTrade();
		String contractId = openTrade.getContract().getContractId();
		long openTs = openTrade.getTradeTimestamp();
		long closeTs = closeTrade.getTradeTimestamp();
		int before = contextBefore > 0 ? contextBefore : DEFAULT_CONTEXT_BEFORE;
		int after = contextAfter > 0 ? contextAfter : DEFAULT_CONTEXT_AFTER;

		List<Bar> bars = fetchBarsAround(contractId, interval, openTs, closeTs, before, after);
		int openIndex = indexOfAnchorBar(bars, openTs);
		int closeIndex = indexOfAnchorBar(bars, closeTs);
		boolean anchorsMatched = openIndex >= 0 && closeIndex >= openIndex;
		if(anchorsMatched) {
			int from = Math.max(0, openIndex - before);
			int to = Math.min(bars.size(), closeIndex + after + 1);
			bars = bars.subList(from, to);
			openIndex -= from;
			closeIndex -= from;
		} else if(!bars.isEmpty()) {
			// 数据服务单次请求存在返回上限时，扩大窗口反而可能截掉锚点附近数据，最终锚点未命中
			log.warn("图表上下文锚点未命中：合约 {} 周期 {} 开仓 {} 平仓 {} 取回K线 {} 根（openIndex={} closeIndex={}）",
					contractId, interval.getAlias(), openTs, closeTs, bars.size(), openIndex, closeIndex);
		}
		List<SnapshotBar> snapshotBars = bars.stream()
				.map(bar -> new SnapshotBar(bar.actionTimestamp(), bar.openPrice(), bar.highPrice(),
						bar.lowPrice(), bar.closePrice(), bar.volumeDelta(), bar.turnoverDelta()))
				.toList();
		Contract contract = marketCenter.getContract(Identifier.of(contractId)).contract();
		return new ChartContextVO(contractId, interval, openTs, closeTs, snapshotBars,
				openIndex, closeIndex, indicatorCalculator.calculate(contract, interval, bars, specs),
				!bars.isEmpty(), anchorsMatched);
	}

	/**
	 * 以开/平仓时间为锚取数：窗口不足则按页前溯/后延（空页也移动游标，覆盖长假），最多 MAX_PAGES 页
	 */
	List<Bar> fetchBarsAround(String contractId, Interval interval, long openTs, long closeTs,
			int before, int after) {
		long pageMs = pageMillis(interval, before + after);
		long from = openTs - pageMs;
		long to = closeTs + Math.max(TimeUnit.DAYS.toMillis(2), interval.getMinutes() * 60_000L * (after + 8));
		List<Bar> bars = List.of();
		for(int page = 0; page < MAX_PAGES; page++) {
			bars = marketDataService.getRangeBars(contractId, interval, from, to);
			int openIndex = indexOfAnchorBar(bars, openTs);
			int closeIndex = indexOfAnchorBar(bars, closeTs);
			// 开仓锚点下标即其之前的K线根数；-1（序列完全晚于开仓时刻）视为前置不足
			boolean beforeEnough = openIndex >= before;
			boolean afterEnough = closeIndex >= 0 && bars.size() - closeIndex - 1 >= after;
			if(beforeEnough && afterEnough) {
				break;
			}
			if(!beforeEnough) {
				from -= pageMs;
			}
			if(!afterEnough) {
				to += pageMs;
			}
		}
		return bars;
	}

	/** 页大小：周期根数 × 稀疏系数（分钟/小时级 ×3、日/周线 ×2）与「2天」的较大者 */
	private static long pageMillis(Interval interval, int totalBars) {
		int factor = interval.getMinutes() >= TimeUnit.DAYS.toMinutes(1) ? 2 : 3;
		return Math.max(TimeUnit.DAYS.toMillis(2), interval.getMinutes() * 60_000L * totalBars * factor);
	}

	/**
	 * 成交时刻所属K线的下标：actionTimestamp 是K线归属（收盘）时刻，发生在 T 的成交
	 * 落在第一根 actionTimestamp >= T 的K线区间内；不存在时返回 -1
	 */
	static int indexOfAnchorBar(List<Bar> bars, long timestamp) {
		for(int i = 0; i < bars.size(); i++) {
			if(bars.get(i).actionTimestamp() >= timestamp) {
				return i;
			}
		}
		return -1;
	}
}
