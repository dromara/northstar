package org.dromara.northstar.indicator;

import java.util.List;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;

public interface MultiIndicator {
	/**
	 * 指标是否已完成初始化
	 * @return
	 */
	boolean isReady();
	/**
	 * 获取指标
	 * @param name
	 * @return
	 */
	Indicator get(String name);
	/**
	 * 获取全部指标
	 * @return
	 */
	List<Indicator> lines();
	/**
	 * 获取该指标的依赖指标
	 * 此接口主要用于暴露指标的依赖关系，从而可以让模组上下文通过该接口递归获取指标的依赖树关系，为指标更新与图表可视化提供入口
	 * @return
	 */
	List<Indicator> dependencies();
	/**
	 * 多个指标线属于同一个组，比如MACD，有三个指标值，就用MACD作为groupName
	 * @return
	 */
	String groupName();
	/**
	 * 获取指标的K线周期
	 */
	Interval timeFrame();
	/**
	 * 获取指标绑定合约
	 * @return
	 */
	Contract contract();
}
