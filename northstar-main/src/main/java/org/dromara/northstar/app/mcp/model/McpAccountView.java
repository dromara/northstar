package org.dromara.northstar.app.mcp.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.dromara.northstar.account.TradeAccount;
import org.dromara.northstar.common.model.core.Account;
import org.dromara.northstar.common.model.core.Order;
import org.dromara.northstar.common.model.core.Position;

import xyz.redtorch.pb.CoreEnum.DirectionEnum;
import xyz.redtorch.pb.CoreEnum.OffsetFlagEnum;
import xyz.redtorch.pb.CoreEnum.OrderStatusEnum;
import xyz.redtorch.pb.CoreEnum.PositionDirectionEnum;

public record McpAccountView(String gatewayId, double balance, double available, double commission, double margin,
		double realizedProfit, double unrealizedProfit, List<PositionView> positions, List<OrderView> pendingOrders) {

	public static McpAccountView from(TradeAccount account) {
		Account state = account.getAccountState();
		return new McpAccountView(account.getId(), account.accountBalance(), account.availableBalance(),
				state == null ? 0 : state.commission(), state == null ? 0 : state.margin(),
				state == null ? 0 : state.realizedProfit(), state == null ? 0 : state.unrealizedProfit(),
				account.getPositions().stream().map(PositionView::from).toList(),
				account.getPendingOrders().stream().map(OrderView::from).toList());
	}

	public record PositionView(String contractId, PositionDirectionEnum direction, double total, double available,
			double openPrice, double lastPrice, double profit, double margin, long updateTimestamp) {
		private static PositionView from(Position position) {
			return new PositionView(position.contract().contractId(), position.positionDirection(), position.position(),
					position.position() - position.frozen(), position.openPrice(),
					position.lastTick() == null ? 0 : position.lastTick().lastPrice(), position.positionProfit(),
					position.useMargin(), position.updateTimestamp());
		}
	}

	public record OrderView(String gatewayId, String originOrderId, String orderId, String contractId,
			DirectionEnum direction, OffsetFlagEnum offsetFlag, OrderStatusEnum status, double price,
			double totalVolume, double tradedVolume, long orderTimestamp, String statusMsg) {
		private static OrderView from(Order order) {
			return new OrderView(order.gatewayId(), order.originOrderId(), order.orderId(),
					order.contract() == null ? null : order.contract().contractId(), order.direction(), order.offsetFlag(),
					order.orderStatus(), order.price(), order.totalVolume(), order.tradedVolume(),
					toEpochMillis(order.orderDate(), order.orderTime()), order.statusMsg());
		}
	}

	private static long toEpochMillis(LocalDate date, LocalTime time) {
		if (date == null || time == null) {
			return 0;
		}
		return LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
	}
}
