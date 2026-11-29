package org.dromara.northstar.indicator;

import java.util.List;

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
	public List<Indicator> dependencies();

}
