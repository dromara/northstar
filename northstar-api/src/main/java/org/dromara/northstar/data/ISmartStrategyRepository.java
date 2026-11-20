package org.dromara.northstar.data;

import java.util.List;
import java.util.Optional;

import org.dromara.northstar.common.model.review.SmartStrategy;

/**
 * AI策略持久化
 */
public interface ISmartStrategyRepository {

	void save(SmartStrategy strategy);

	Optional<SmartStrategy> findById(String id);

	List<SmartStrategy> findAll();

	void deleteById(String id);
}
