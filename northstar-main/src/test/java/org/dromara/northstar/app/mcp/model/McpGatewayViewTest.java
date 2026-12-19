package org.dromara.northstar.app.mcp.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.dromara.northstar.common.model.GatewayDescription;
import org.dromara.northstar.common.model.GatewayVO;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class McpGatewayViewTest {

	@Test
	void gatewaySettingsNeverAppearInView() {
		GatewayDescription description = GatewayDescription.builder()
				.gatewayId("gw")
				.settings(Map.of("password", "secret-value"))
				.build();
		McpGatewayView view = McpGatewayView.from(GatewayVO.builder().description(description).build());
		String json = new JsonMapper().writeValueAsString(view);
		assertThat(json).contains("gatewayId").doesNotContain("settings", "secret-value", "password");
	}

	@Test
	void passwordMetadataHasNoValue() {
		org.dromara.northstar.common.model.ComponentField field = new org.dromara.northstar.common.model.ComponentField();
		field.setName("password");
		field.setType(org.dromara.northstar.common.constant.FieldType.PASSWORD);
		field.setValue("secret-value");
		McpComponentFieldView view = McpComponentFieldView.from(field);
		assertThat(view.value()).isNull();
		assertThat(view.type()).isEqualTo(org.dromara.northstar.common.constant.FieldType.PASSWORD);
	}
}
