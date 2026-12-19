package org.dromara.northstar.account;

import org.dromara.northstar.common.exception.IllegalOrderRequestException;
import org.dromara.northstar.common.model.core.SubmitOrderReq;
import org.dromara.northstar.common.model.core.Tick;
import org.dromara.northstar.gateway.IMarketCenter;

public class OrderCostEstimator {

	private final IMarketCenter mktCenter;

	public OrderCostEstimator(IMarketCenter mktCenter) {
		this.mktCenter = mktCenter;
	}

	public double estimateOpenCost(SubmitOrderReq orderReq) {
		double price = orderReq.price();
		if (price == 0) {
			price = mktCenter.lastTick(orderReq.contract())
					.map(Tick::lastPrice)
					.orElseThrow(IllegalOrderRequestException::new);
		}
		double margin = orderReq.contract().contractDefinition().marginRatio();
		double cost = price * orderReq.volume() * orderReq.contract().multiplier() * margin;
		if (!Double.isFinite(price) || price <= 0 || !Double.isFinite(cost) || cost < 0) {
			throw new IllegalOrderRequestException();
		}
		return cost;
	}
}
