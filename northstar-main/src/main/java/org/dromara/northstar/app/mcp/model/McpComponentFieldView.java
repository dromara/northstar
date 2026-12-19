package org.dromara.northstar.app.mcp.model;

import org.dromara.northstar.common.constant.FieldType;
import org.dromara.northstar.common.model.ComponentField;

public record McpComponentFieldView(String label, String description, String name, int order, FieldType type,
		Object value, String unit, String[] options, String[] optionsVal, String placeholder, boolean required,
		double min, double max) {

	public static McpComponentFieldView from(ComponentField field) {
		Object value = field.getType() == FieldType.PASSWORD ? null : field.getValue();
		return new McpComponentFieldView(field.getLabel(), field.getDescription(), field.getName(), field.getOrder(),
				field.getType(), value, field.getUnit(), field.getOptions(), field.getOptionsVal(), field.getPlaceholder(),
				field.isRequired(), field.getMin(), field.getMax());
	}
}
