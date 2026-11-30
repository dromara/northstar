package org.dromara.northstar.indicator.meta;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.dromara.northstar.common.constant.IndicatorPlacement;

/**
 * 图表指标类型自描述标注：标注在指标实现类上，
 * 框架扫描后自动生成图表指标类型元数据（类型、参数、主副图归属、单/多值），
 * 新增指标只需实现类上标注本注解，无需额外的注册动作。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ChartIndicatorType {

	/** 指标类型（如 MA/MACD/BOLL），与服务端重算 IndicatorSpec.type 对应 */
	String type();

	/** 默认参数（有序，与构造参数个数一致；空数组表示无参指标） */
	int[] defaultParams() default {};

	/**
	 * 主副图归属兜底值：仅当类无法实例化探测（如 ZIGZAG 批量算法）时生效；
	 * 可实例化的指标类以实例的 placement() 为准
	 */
	IndicatorPlacement placement() default IndicatorPlacement.MAIN;
}
