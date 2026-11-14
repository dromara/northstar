package org.dromara.northstar.event;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import org.dromara.northstar.account.AccountManager;
import org.dromara.northstar.account.TradeAccount;
import org.dromara.northstar.common.event.AbstractEventHandler;
import org.dromara.northstar.common.event.GenericEventHandler;
import org.dromara.northstar.common.event.NorthstarEvent;
import org.dromara.northstar.common.event.NorthstarEventType;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.common.model.core.Account;
import org.dromara.northstar.common.model.core.Order;
import org.dromara.northstar.common.model.core.Position;
import org.dromara.northstar.common.model.core.Trade;

/**
 * 处理账户相关操作
 * @author KevinHuangwl
 *
 */
public class AccountHandler extends AbstractEventHandler implements GenericEventHandler{

	private AccountManager accountMgr;
	
	private static final Set<NorthstarEventType> TARGET_TYPE = EnumSet.of(
			NorthstarEventType.ACCOUNT,
			NorthstarEventType.POSITION,
			NorthstarEventType.TRADE,
			NorthstarEventType.ORDER
	); 
			
	public AccountHandler(AccountManager accountMgr) {
		this.accountMgr = accountMgr;
	}
	
	@Override
	public synchronized void doHandle(NorthstarEvent e) {
		switch(e.getEvent()) {
		case ACCOUNT -> {
			Account af = (Account) e.getData();
			TradeAccount account = getAccount(af.gatewayId());
			if(Objects.nonNull(account)) {
				account.onAccount(af);
			}
		}
		case POSITION -> {
			Position pf = (Position) e.getData();
			TradeAccount account = getAccount(pf.gatewayId());
			if(Objects.nonNull(account)) {
				account.onPosition(pf);
			}
		}
		case TRADE -> {
			Trade tf = (Trade) e.getData();
			TradeAccount account = getAccount(tf.gatewayId());
			if(Objects.nonNull(account)) {
				account.onTrade(tf);
			}
		}
		case ORDER -> {
			Order of = (Order) e.getData();
			TradeAccount account = getAccount(of.gatewayId());
			if(Objects.nonNull(account)) {
				account.onOrder(of);
			}
		}
		default -> throw new IllegalArgumentException("Unexpected value: " + e.getEvent());
		}
	}
	
	// 事件是异步处理的，账户网关可能在此之前已被移除，此时事件已无意义，由调用方判空跳过
	private TradeAccount getAccount(String gatewayId) {
		return accountMgr.get(Identifier.of(gatewayId));
	}
	
	@Override
	public boolean canHandle(NorthstarEventType eventType) {
		return TARGET_TYPE.contains(eventType);
	}
	
}
