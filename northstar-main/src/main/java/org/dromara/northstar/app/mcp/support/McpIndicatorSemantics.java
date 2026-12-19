package org.dromara.northstar.app.mcp.support;

public final class McpIndicatorSemantics {

	public static final String DESCRIPTION = """
			指标线语义：specType=指标算法类型（如 MACD/BOLL）；group=同一次指标计算所属的组；name=组内指标线名称。
			相同 group、相同 timestamp 的值对应同一根 K 线；单值指标的 group 可包含参数（如 EMA20）。
			MACD 的 DIFF、DEA、MACD 三条线属于一组，其中 MACD 线通常表示 MACD 柱，不代表整个指标。
			placement/style/type 主要用于图表展示；unsettled=true 表示 K 线未收盘，数值仍可能变化。
			""";

	private McpIndicatorSemantics() {
	}
}
