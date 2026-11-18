package org.dromara.northstar.data.jdbc;

import java.util.List;
import java.util.Optional;
import java.util.stream.StreamSupport;

import org.dromara.northstar.common.model.review.SmartStrategy;
import org.dromara.northstar.data.ISmartStrategyRepository;
import org.dromara.northstar.data.jdbc.entity.SmartStrategyDO;

public class SmartStrategyRepoAdapter implements ISmartStrategyRepository {

	private SmartStrategyRepository delegate;

	public SmartStrategyRepoAdapter(SmartStrategyRepository delegate) {
		this.delegate = delegate;
	}

	@Override
	public void save(SmartStrategy strategy) {
		delegate.save(SmartStrategyDO.convertFrom(strategy));
	}

	@Override
	public Optional<SmartStrategy> findById(String id) {
		return delegate.findById(id).map(SmartStrategyDO::convertTo);
	}

	@Override
	public List<SmartStrategy> findAll() {
		return StreamSupport.stream(delegate.findAll().spliterator(), false)
				.map(SmartStrategyDO::convertTo)
				.toList();
	}

	@Override
	public void deleteById(String id) {
		delegate.deleteById(id);
	}
}
