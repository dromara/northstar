package org.dromara.northstar.app.mcp.tool;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.config.McpProperties;
import org.dromara.northstar.app.mcp.model.McpChartView;
import org.dromara.northstar.app.mcp.model.McpPage;
import org.dromara.northstar.app.mcp.model.McpTickView;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpIndicatorSemantics;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.service.ChartDataService;
import org.dromara.northstar.app.service.IndicatorTypeService;
import org.dromara.northstar.app.service.MarketDataService;
import org.dromara.northstar.common.constant.ChannelType;
import org.dromara.northstar.common.constant.DateTimeConstant;
import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.BarVO;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.review.IndicatorSpec;
import org.dromara.northstar.gateway.IContract;
import org.dromara.northstar.gateway.mktdata.MarketCenter;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class MarketMcpTools {

	private static final int MAX_INDICATORS_PER_REQUEST = 20;
	private final MarketDataService marketDataService;
	private final ChartDataService chartDataService;
	private final MarketCenter marketCenter;
	private final IndicatorTypeService indicatorTypeService;
	private final McpToolExecutor executor;
	private final McpProperties properties;

	public MarketMcpTools(MarketDataService marketDataService, ChartDataService chartDataService,
			MarketCenter marketCenter, IndicatorTypeService indicatorTypeService, McpToolExecutor executor,
			McpProperties properties) {
		this.marketDataService = marketDataService;
		this.chartDataService = chartDataService;
		this.marketCenter = marketCenter;
		this.indicatorTypeService = indicatorTypeService;
		this.executor = executor;
		this.properties = properties;
	}

	@McpTool(name = "northstar_market_active_ticks", description = "查询全部活跃合约的最新行情快照",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult activeTicks(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_market_active_ticks", McpScope.READ, "market",
				() -> marketDataService.getActiveTicks().stream().map(McpTickView::from).toList());
	}

	@McpTool(name = "northstar_market_range_bars", description = "按时间窗查询历史 K 线，时间均为 epoch 毫秒",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = true))
	public CallToolResult rangeBars(McpSyncRequestContext context,
			@McpToolParam(description = "完整合约 ID") String contractId,
			@McpToolParam(description = "周期别名，如 1m、15m、1h、1d") String interval,
			@McpToolParam(description = "开始时间 epoch 毫秒") Long fromTime,
			@McpToolParam(description = "结束时间 epoch 毫秒") Long toTime,
			@McpToolParam(required = false, description = "最大返回条数") Integer limit) {
		String target = contractId == null ? "unknown" : contractId;
		return executor.execute(context, "northstar_market_range_bars", McpScope.READ, target, () -> {
			validateTimeRange(contractId, interval, fromTime, toTime);
			int size = McpValidation.limit(limit, properties.getMaxBarsPerResponse(), properties.getMaxBarsPerResponse());
			Interval barInterval = Interval.fromAlias(interval);
			var bars = marketDataService.getRangeBars(contractId, barInterval, fromTime, toTime).stream()
					.map(bar -> BarVO.builder()
							.timestamp(bar.actionTimestamp()).open(bar.openPrice()).close(bar.closePrice())
							.high(bar.highPrice()).low(bar.lowPrice()).volume(bar.volumeDelta())
							.turnover(bar.turnoverDelta()).oi(bar.openInterest())
							.tradingDay(bar.tradingDay().format(DateTimeConstant.D_FORMAT_INT_FORMATTER))
							.interval(interval).build())
					.toList();
			return McpPage.of(bars, size);
		});
	}

	@McpTool(name = "northstar_market_chart", description = "查询与前端图表一致的 K 线及服务端重算指标序列，自动适配实时与回放合约。" + McpIndicatorSemantics.DESCRIPTION,
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = true))
	public CallToolResult chart(McpSyncRequestContext context,
			@McpToolParam(description = "完整合约 ID") String contractId,
			@McpToolParam(description = "周期别名，如 1m、15m、1h、1d") String interval,
			@McpToolParam(description = "开始时间 epoch 毫秒") Long fromTime,
			@McpToolParam(description = "结束时间 epoch 毫秒") Long toTime,
			@McpToolParam(required = false, description = "完整指标规格列表，与前端 IndicatorSpec 一致；类型须来自 northstar_indicator_types，EMA.period 必须为正整数；增减指标需提交完整新列表，空列表不返回指标") List<IndicatorSpec> indicators,
			@McpToolParam(required = false, description = "最大返回 K 线条数，指标序列按相同时间窗裁剪") Integer limit) {
		String target = contractId == null ? "unknown" : contractId;
		return executor.execute(context, "northstar_market_chart", McpScope.READ, target, () -> {
			validateTimeRange(contractId, interval, fromTime, toTime);
			validateIndicators(indicators);
			int size = McpValidation.limit(limit, properties.getMaxBarsPerResponse(), properties.getMaxBarsPerResponse());
			Interval barInterval = Interval.fromAlias(interval);
			IContract contract = marketCenter.getContract(Identifier.of(contractId));
			var chart = contract.contract().channelType() == ChannelType.PLAYBACK
					? chartDataService.playbackChart(contractId, barInterval, fromTime, toTime, indicators)
					: chartDataService.chart(contractId, barInterval, fromTime, toTime, indicators);
			return McpChartView.of(chart, size);
		});
	}

	private void validateIndicators(List<IndicatorSpec> indicators) {
		if (indicators == null) {
			return;
		}
		if (indicators.size() > MAX_INDICATORS_PER_REQUEST) {
			throw McpToolException.invalidArgument("单次最多查询 " + MAX_INDICATORS_PER_REQUEST + " 个指标");
		}
		for (int i = 0; i < indicators.size(); i++) {
			IndicatorSpec spec = indicators.get(i);
			if (spec == null) {
				throw McpToolException.invalidArgument("指标规格不能为空");
			}
			String type = McpValidation.requireText(spec.type(), "indicators.type");
			if (indicatorTypeService.of(type).isEmpty()) {
				throw McpToolException.invalidArgument("不支持的指标类型[" + type + "]，可用类型请查询 northstar_indicator_types");
			}
			if ("EMA".equalsIgnoreCase(type.trim())) {
				validateEmaPeriod(spec.params(), i);
			}
		}
	}

	private void validateEmaPeriod(Map<String, Object> params, int index) {
		if (params == null) {
			return;
		}
		String key = params.get("period") != null ? "period" : "p1";
		Object value = params.get(key);
		if (value == null) {
			return;
		}
		String field = "indicators[" + index + "].params." + key;
		try {
			if (new BigDecimal(value.toString().trim()).intValueExact() < 1) {
				throw McpToolException.invalidArgument(field + " 必须是正整数");
			}
		} catch (NumberFormatException | ArithmeticException e) {
			throw McpToolException.invalidArgument(field + " 必须是正整数");
		}
	}

	private void validateTimeRange(String contractId, String interval, Long fromTime, Long toTime) {
		McpValidation.requireText(contractId, "contractId");
		McpValidation.requireText(interval, "interval");
		if (fromTime == null || toTime == null || fromTime <= 0 || toTime <= fromTime) {
			throw McpToolException.invalidArgument("fromTime/toTime 必须为正数且 toTime 晚于 fromTime");
		}
		if (toTime - fromTime > TimeUnit.DAYS.toMillis(properties.getMaxMarketQueryRangeDays())) {
			throw McpToolException.invalidArgument("查询时间跨度超过配置上限");
		}
	}
}
