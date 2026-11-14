package org.dromara.northstar.event;

import org.dromara.northstar.account.GatewayManager;
import org.dromara.northstar.common.event.AbstractEventHandler;
import org.dromara.northstar.common.event.GenericEventHandler;
import org.dromara.northstar.common.event.NorthstarEvent;
import org.dromara.northstar.common.event.NorthstarEventType;
import org.dromara.northstar.common.model.Identifier;
import org.dromara.northstar.data.IGatewayRepository;
import org.dromara.northstar.gateway.Gateway;
import org.dromara.northstar.gateway.IContractManager;
import org.dromara.northstar.gateway.MarketGateway;

import lombok.extern.slf4j.Slf4j;

/**
 * 处理连接相关操作
 * @author KevinHuangwl
 *
 */
@Slf4j
public class ConnectionHandler extends AbstractEventHandler implements GenericEventHandler{
	
	protected GatewayManager gatewayMgr;
	protected IContractManager contractMgr;
	protected IGatewayRepository gatewayRepo;
	
	public ConnectionHandler(GatewayManager gatewayMgr, IContractManager contractMgr, IGatewayRepository gatewayRepo) {
		this.gatewayMgr = gatewayMgr;
		this.contractMgr = contractMgr;
		this.gatewayRepo = gatewayRepo;
	}

	@Override
	public void doHandle(NorthstarEvent e) {
		String gatewayId = (String) e.getData();
		Identifier id = Identifier.of(gatewayId);
		// 事件是异步处理的，网关可能在此之前已被移除，此时无需任何操作
		if(!gatewayMgr.contains(id)) {
			log.debug("[{}]-就绪事件到达时网关已移除，忽略", gatewayId);
			return;
		}
		log.info("[{}]-已可用", gatewayId);
		Gateway gateway = gatewayMgr.get(id);
		if(gateway instanceof MarketGateway mktGateway) {
			mktGateway.subscribe();
		}
	}
	

	@Override
	public boolean canHandle(NorthstarEventType eventType) {
		return eventType == NorthstarEventType.GATEWAY_READY;
	}

}
