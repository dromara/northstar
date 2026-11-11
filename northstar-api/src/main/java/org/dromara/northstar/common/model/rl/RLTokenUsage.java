package org.dromara.northstar.common.model.rl;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单次大模型调用的 token 消耗。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RLTokenUsage {

	/** 输入（prompt）token 数 */
	private Integer promptTokens;

	/** 输出（completion）token 数 */
	private Integer completionTokens;

	/** 总消耗 token 数 */
	private Integer totalTokens;
}
