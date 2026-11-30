package org.dromara.northstar.indicator;

import org.dromara.northstar.common.constant.Interval;
import org.dromara.northstar.common.model.core.Contract;
import org.dromara.northstar.indicator.model.Configuration;

public abstract class AbstractMultiIndicator implements MultiIndicator{
	
	protected Contract contract;
	protected Interval interval;
	
	protected AbstractMultiIndicator(Contract contract, Interval interval) {
		this.contract = contract;
		this.interval = interval;
	}

	protected AbstractMultiIndicator(Configuration cfg) {
		this(cfg.contract(), cfg.interval());
	}

	@Override
	public Interval timeFrame() {
		return interval;
	}

	@Override
	public Contract contract() {
		return contract;
	}

}
