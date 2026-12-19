package org.dromara.northstar.app.mcp.model;

import java.util.List;
import java.util.Map;

import org.dromara.northstar.common.model.ComponentField;
import org.dromara.northstar.common.model.StrategyMetaInfo;
import org.springframework.ai.mcp.annotation.McpToolParam;

import com.alibaba.fastjson2.JSON;

public record McpStrategyCommand(String name, String className,
		@McpToolParam(required = false) List<Map<String, Object>> settings) {

	public StrategyMetaInfo toStrategyMetaInfo() {
		List<ComponentField> fields = settings == null ? List.of()
				: settings.stream().map(value -> JSON.parseObject(JSON.toJSONString(value), ComponentField.class)).toList();
		return StrategyMetaInfo.builder().name(name).className(className).settings(fields).build();
	}
}
