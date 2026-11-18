package org.dromara.northstar.review;

import java.util.List;

import org.dromara.northstar.common.model.review.SmartStrategy;
import org.dromara.northstar.common.model.review.SmartStrategyUpdateDTO;
import org.dromara.northstar.common.model.review.SmartStrategyVO;
import org.dromara.northstar.data.ISmartStrategyRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

/**
 * 智能策略维护：查询、修改（名称/提示词/启停）、删除。
 * 策略独立存续于来源账户，账户或交易记录被移除不影响策略及其案例快照。
 */
@Service
public class SmartStrategyService {

	@Autowired
	private ISmartStrategyRepository strategyRepo;

	/**
	 * 策略摘要列表（不含案例快照全文）
	 */
	public List<SmartStrategyVO> list() {
		return strategyRepo.findAll().stream()
				.map(SmartStrategyVO::of)
				.sorted((a, b) -> Long.compare(b.createdAt(), a.createdAt()))
				.toList();
	}

	public SmartStrategy get(String id) {
		return strategyRepo.findById(id)
				.orElseThrow(() -> new IllegalArgumentException("智能策略不存在: " + id));
	}

	/**
	 * 修改策略（名称/提示词/启用状态，仅更新非空字段）
	 */
	public synchronized SmartStrategy update(String id, SmartStrategyUpdateDTO dto) {
		SmartStrategy strategy = get(id);
		if(dto.name() != null) {
			Assert.hasText(dto.name(), "策略名称不能为空");
		}
		if(dto.prompt() != null) {
			Assert.hasText(dto.prompt(), "策略提示词不能为空");
		}
		SmartStrategy updated = new SmartStrategy(strategy.id(),
				dto.name() != null ? dto.name() : strategy.name(),
				strategy.accountId(),
				dto.prompt() != null ? dto.prompt() : strategy.prompt(),
				dto.enabled() != null ? dto.enabled() : strategy.enabled(),
				strategy.cases(), strategy.provider(), strategy.createdAt(), System.currentTimeMillis());
		strategyRepo.save(updated);
		return updated;
	}

	/**
	 * 删除策略（案例快照随策略一并删除）
	 */
	public void delete(String id) {
		get(id);
		strategyRepo.deleteById(id);
	}
}
