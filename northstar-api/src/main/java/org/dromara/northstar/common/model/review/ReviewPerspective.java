package org.dromara.northstar.common.model.review;

import org.dromara.northstar.common.constant.Interval;

/**
 * 单周期视角：该周期的图表视角配置 + 用户在本周期下的观察
 * @param interval	K线周期
 * @param comment	该周期视角下的趋势/形态/关键位/买卖依据（自由文本）
 */
public record ReviewPerspective(
		Interval interval,
		String comment) {

}
