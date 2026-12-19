package org.dromara.northstar.app.mcp.tool;

import org.dromara.northstar.app.mcp.config.McpComponent;
import org.dromara.northstar.app.mcp.model.McpModuleEnablePreview;
import org.dromara.northstar.app.mcp.model.McpModuleCommand;
import org.dromara.northstar.app.mcp.model.McpPage;
import org.dromara.northstar.app.mcp.security.McpAuthorizationService;
import org.dromara.northstar.app.mcp.security.McpConfirmationService;
import org.dromara.northstar.app.mcp.security.McpScope;
import org.dromara.northstar.app.mcp.support.McpToolException;
import org.dromara.northstar.app.mcp.support.McpToolExecutor;
import org.dromara.northstar.app.mcp.support.McpValidation;
import org.dromara.northstar.app.service.ModuleService;
import org.dromara.northstar.common.constant.ModuleUsage;
import org.dromara.northstar.common.exception.NoSuchModuleException;
import org.dromara.northstar.common.model.ModuleDescription;
import org.dromara.northstar.common.model.ModuleVO;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.ai.mcp.annotation.context.McpSyncRequestContext;

import io.modelcontextprotocol.spec.McpSchema.CallToolResult;

@McpComponent
public class ModuleMcpTools {

	private final ModuleService moduleService;
	private final McpToolExecutor executor;
	private final McpConfirmationService confirmationService;
	private final McpAuthorizationService authorizationService;

	public ModuleMcpTools(ModuleService moduleService, McpToolExecutor executor,
			McpConfirmationService confirmationService, McpAuthorizationService authorizationService) {
		this.moduleService = moduleService;
		this.executor = executor;
		this.confirmationService = confirmationService;
		this.authorizationService = authorizationService;
	}

	@McpTool(name = "northstar_module_list", description = "查询模组配置和运行状态",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult list(McpSyncRequestContext context) {
		return executor.execute(context, "northstar_module_list", McpScope.READ, "modules",
				() -> McpPage.of(moduleService.getModules(), 500));
	}

	@McpTool(name = "northstar_module_runtime", description = "查询模组资金、绩效和持仓运行时状态",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult runtime(McpSyncRequestContext context,
			@McpToolParam(description = "模组名称") String moduleName) {
		return executor.execute(context, "northstar_module_runtime", McpScope.READ, moduleName,
				() -> moduleService.getRuntime(McpValidation.requireText(moduleName, "moduleName")));
	}

	@McpTool(name = "northstar_module_deals", description = "查询模组开平成交记录，最新记录优先",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult deals(McpSyncRequestContext context,
			@McpToolParam(description = "模组名称") String moduleName,
			@McpToolParam(required = false, description = "返回条数，默认 100，最大 500") Integer limit) {
		return executor.execute(context, "northstar_module_deals", McpScope.READ, moduleName, () -> {
			McpValidation.requireText(moduleName, "moduleName");
			int size = McpValidation.limit(limit, 500, 100);
			return McpPage.of(moduleService.getDealRecords(moduleName), size);
		});
	}

	@McpTool(name = "northstar_module_create", description = "创建交易模组",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult create(McpSyncRequestContext context,
			@McpToolParam(description = "完整模组配置") McpModuleCommand description) {
		return executor.execute(context, "northstar_module_create", McpScope.WRITE,
				description == null ? "unknown" : description.name(), () -> {
					ModuleDescription model = toModuleDescription(description);
					return moduleService.createModule(model);
				});
	}

	@McpTool(name = "northstar_module_update", description = "更新模组配置，reset 为 true 时重建并清空运行状态",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult update(McpSyncRequestContext context,
			@McpToolParam(description = "完整模组配置") McpModuleCommand description,
			@McpToolParam(description = "是否重置模组") Boolean reset) {
		return executor.execute(context, "northstar_module_update", McpScope.WRITE,
				description == null ? "unknown" : description.name(), () -> {
					ModuleDescription model = toModuleDescription(description);
					if (reset == null) {
						throw McpToolException.invalidArgument("reset 不能为空");
					}
					return moduleService.updateModule(model, reset);
				});
	}

	@McpTool(name = "northstar_module_remove", description = "删除模组及其运行状态和成交记录",
			annotations = @McpTool.McpAnnotations(destructiveHint = true))
	public CallToolResult remove(McpSyncRequestContext context,
			@McpToolParam(description = "模组名称") String moduleName) {
		return executor.execute(context, "northstar_module_remove", McpScope.WRITE, moduleName, () -> {
			moduleService.removeModule(McpValidation.requireText(moduleName, "moduleName"));
			return null;
		});
	}

	@McpTool(name = "northstar_module_prepare_enable", description = "预检模组启用风险并获取一次性确认 token",
			annotations = @McpTool.McpAnnotations(readOnlyHint = true, destructiveHint = false, openWorldHint = false))
	public CallToolResult prepareEnable(McpSyncRequestContext context,
			@McpToolParam(description = "模组名称") String moduleName) {
		return executor.execute(context, "northstar_module_prepare_enable", () -> enableScope(moduleName), moduleName, () -> {
			ModuleDescription description = moduleDescription(moduleName);
			String token = confirmationService.issue(authorizationService.principal(context), "northstar_module_enable",
					moduleName);
			McpScope scope = description.getUsage() == ModuleUsage.PROD ? McpScope.TRADE_LIVE : McpScope.WRITE;
			return new McpModuleEnablePreview(moduleName, description.getUsage(), description.getBindedAccounts(),
					description.getBindedContracts(), scope.value(), token);
		});
	}

	@McpTool(name = "northstar_module_enable", description = "启用模组；PROD 模组需要预确认 token 和实盘权限",
			annotations = @McpTool.McpAnnotations(destructiveHint = true, openWorldHint = true))
	public CallToolResult enable(McpSyncRequestContext context,
			@McpToolParam(description = "模组名称") String moduleName,
			@McpToolParam(required = false, description = "PROD 启用时必填的预确认 token") String confirmationToken) {
		return executor.execute(context, "northstar_module_enable", () -> enableScope(moduleName), moduleName, () -> {
			if (moduleDescription(moduleName).getUsage() == ModuleUsage.PROD) {
				confirmationService.consume(authorizationService.principal(context), "northstar_module_enable", moduleName,
						confirmationToken);
			}
			moduleService.enableModule(moduleName);
			return null;
		});
	}

	@McpTool(name = "northstar_module_disable", description = "停用模组以阻止后续策略下单",
			annotations = @McpTool.McpAnnotations(idempotentHint = true))
	public CallToolResult disable(McpSyncRequestContext context,
			@McpToolParam(description = "模组名称") String moduleName) {
		return executor.execute(context, "northstar_module_disable", McpScope.WRITE, moduleName, () -> {
			moduleService.disableModule(McpValidation.requireText(moduleName, "moduleName"));
			return null;
		});
	}

	private ModuleDescription toModuleDescription(McpModuleCommand command) {
		if (command == null) {
			throw McpToolException.invalidArgument("description 不能为空");
		}
		ModuleDescription description = command.toModuleDescription();
		McpValidation.requireText(description.getName(), "name");
		if (description.getUsage() == null || description.getType() == null) {
			throw McpToolException.invalidArgument("模组 type 和 usage 不能为空");
		}
		McpValidation.positiveFinite(description.getDefaultVolume(), "defaultVolume", false);
		return description;
	}

	private McpScope enableScope(String moduleName) {
		return moduleDescription(moduleName).getUsage() == ModuleUsage.PROD ? McpScope.TRADE_LIVE : McpScope.WRITE;
	}

	private ModuleDescription moduleDescription(String moduleName) {
		McpValidation.requireText(moduleName, "moduleName");
		return moduleService.getModules().stream()
				.filter(module -> moduleName.equals(module.getDescription().getName()))
				.findFirst()
				.map(ModuleVO::getDescription)
				.orElseThrow(() -> new NoSuchModuleException(moduleName));
	}
}
