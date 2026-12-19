package org.dromara.northstar.app.mcp.tool;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpComponentFieldView;
import org.dromara.northstar.app.mcp.model.McpPage;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.service.IndicatorTypeService;
import org.dromara.northstar.app.service.MetaDataService;
import org.dromara.northstar.common.constant.ChannelType;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class MetadataMcpTools {

	private final MetaDataService metaDataService;
	private final IndicatorTypeService indicatorTypeService;
	private final McpToolExecutor executor;

	public MetadataMcpTools(MetaDataService metaDataService, IndicatorTypeService indicatorTypeService,
			McpToolExecutor executor) {
		this.metaDataService = metaDataService;
		this.indicatorTypeService = indicatorTypeService;
		this.executor = executor;
	}

	@McpTool(name = "northstar_contract_search", description = "按网关渠道和通配符查询可用合约",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult searchContracts(McpSyncRequestContext context,
			@McpToolParam(description = "网关渠道，如 SIM、PLAYBACK、CTP") ChannelType channel,
			@McpToolParam(required = false, description = "名称或统一合约代码通配符，可为空") String query,
			@McpToolParam(required = false, description = "返回条数，默认 50，最大 100") Integer limit) {
		return executor.execute(context, "northstar_contract_search", McpScope.READ, channel == null ? "unknown" : channel.name(),
				() -> {
					if (channel == null) {
						throw McpToolException.invalidArgument("channel 不能为空");
					}
					String normalized = query == null ? "" : query.trim();
					if (normalized.length() > 100 || !normalized.matches("[\\p{L}\\p{N}@_*+.\\-]*")) {
						throw McpToolException.invalidArgument("query 仅支持文字、数字、@、_、*、+、.、-，且不超过 100 字符");
					}
					int size = McpValidation.limit(limit, 100, 50);
					return McpPage.of(metaDataService.availableContracts(channel, normalized), size);
				});
	}

	@McpTool(name = "northstar_strategy_list", description = "查询可用交易策略及参数元数据",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult listStrategies(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_strategy_list", McpScope.READ, "strategies",
				metaDataService::strategySettingsMeta);
	}

	@McpTool(name = "northstar_indicator_types", description = "查询图表指标类型、默认参数、单多值及主副图归属",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult indicatorTypes(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_indicator_types", McpScope.READ, "indicators",
				indicatorTypeService::all);
	}

	@McpTool(name = "northstar_gateway_metadata", description = "查询网关配置字段元数据，密码字段不返回当前值",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult gatewayMetadata(McpSyncRequestContext context,
			@McpToolParam(description = "网关渠道") ChannelType channel) {
		return executor.execute(context, "northstar_gateway_metadata", McpScope.READ,
				channel == null ? "unknown" : channel.name(), () -> {
					if (channel == null) {
						throw McpToolException.invalidArgument("channel 不能为空");
					}
					Map<ChannelType, Collection<McpComponentFieldView>> result = new LinkedHashMap<>();
					metaDataService.gatewaySettingsMeta().forEach((key, fields) -> {
						if (key == channel) {
							result.put(key, fields.stream().map(McpComponentFieldView::from).toList());
						}
					});
					return result;
				});
	}
}
