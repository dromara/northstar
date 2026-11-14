package org.dromara.northstar.app.restful;

import org.dromara.northstar.app.service.ContractConfigService;
import org.dromara.northstar.app.service.CustomIndicatorService;
import org.dromara.northstar.app.service.GatewayService;
import org.dromara.northstar.app.service.ModuleService;
import org.dromara.northstar.app.rl.RLTrainingService;
import org.dromara.northstar.common.constant.GatewayUsage;
import org.dromara.northstar.event.SseBroadcastHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Profile({"e2e", "dev"})
@RestController
@RequestMapping("northstar/reset")
public class ResetController {
	
	@Autowired
	private GatewayService gwService;
	
	@Autowired
	private ModuleService moduleService;
	
	@Autowired
	private SseBroadcastHandler broadcastHandler;
	
	@Autowired
	private CustomIndicatorService customIndicatorService;
	
	@Autowired
	private ContractConfigService contractConfigService;
	
	@Autowired
	private RLTrainingService rlTrainingService;

	@DeleteMapping
	public void reset() {
		log.info("重置程序");
		// 停止并清空 RL 训练任务
		rlTrainingService.resetAll();
		// 移除模组
		moduleService.getModules().stream()
			.forEach(m -> tryRun(() -> moduleService.removeModule(m.getDescription().getName()), "模组"));
		// 全部断开
		gwService.findAllGateway().stream()
			.forEach(gw -> tryRun(() -> gwService.disconnect(gw.getDescription().getGatewayId()), "网关"));
		// 移除交易网关
		gwService.findAllGateway().stream()
			.filter(gw -> gw.getDescription().getGatewayUsage() == GatewayUsage.TRADE)
			.forEach(gw -> tryRun(() -> gwService.removeGateway(gw.getDescription().getGatewayId()), "交易网关"));
		// 移除行情网关
		gwService.findAllGateway().stream()
			.filter(gw -> gw.getDescription().getGatewayUsage() == GatewayUsage.MARKET_DATA)
			.forEach(gw -> tryRun(() -> gwService.removeGateway(gw.getDescription().getGatewayId()), "行情网关"));
		// 移除自定义指标
		customIndicatorService.findAll().stream()
			.forEach(ind -> tryRun(() -> customIndicatorService.delete(ind.getId()), "指标"));
		
		// 移除合约配置
		contractConfigService.findAll("", true).stream()
			.forEach(vo -> tryRun(() -> contractConfigService.resetToDefault(vo.getContractId()), "合约配置"));
		
		broadcastHandler.resetCache();
	}

	// 重置是尽力而为的清理：内存态与库表可能因同 JVM 内其他 Spring 上下文的操作而脱节，
	// 单项失败不应中断整体重置
	private void tryRun(Runnable action, String category) {
		try {
			action.run();
		} catch (Exception e) {
			log.warn("重置{}时忽略异常：{}", category, e.getMessage());
		}
	}
}
