package org.dromara.northstar.rl.env;

/**
 * {@link MarketReplay#advanceBar()} 的返回状态。
 */
public enum AdvanceResult {

	/** 正常推进 */
	OK,
	/** 数据耗尽：episode 正常截断（truncated），不是失败 */
	EXHAUSTED
}
