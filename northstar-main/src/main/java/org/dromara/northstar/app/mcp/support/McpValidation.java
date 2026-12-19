package org.dromara.northstar.app.mcp.support;

public final class McpValidation {

	private McpValidation() {
	}

	public static String requireText(String value, String name) {
		if (value == null || value.isBlank()) {
			throw McpToolException.invalidArgument(name + " 不能为空");
		}
		return value.trim();
	}

	public static int limit(Integer value, int maximum, int defaultValue) {
		int result = value == null || value == 0 ? defaultValue : value;
		if (result < 1 || result > maximum) {
			throw McpToolException.invalidArgument("limit 必须在 1 到 " + maximum + " 之间");
		}
		return result;
	}

	public static void positiveFinite(double value, String name, boolean allowZero) {
		if (!Double.isFinite(value) || (allowZero ? value < 0 : value <= 0)) {
			throw McpToolException.invalidArgument(name + (allowZero ? " 必须是非负有限数值" : " 必须是正有限数值"));
		}
	}
}
